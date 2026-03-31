package simulation.algorithms;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import org.cloudbus.cloudsim.Cloudlet;
import org.cloudbus.cloudsim.Vm;

/**
 * Improved discrete PSO with:
 * - energy-aware estimator (makespan + load variance penalty)
 * - inertia that decreases over iterations
 * - elitism (best always kept)
 * - swap-mutation to keep diversity
 * - ability to seed multiple particles (via setSeedMappingPerturbations)
 */
public class PSOAlgorithm implements Algorithm {
    private int swarmSize = 40;
    private int iterations = 250;
    private double inertiaStart = 0.9;
    private double inertiaEnd = 0.3;
    private double cPersonal = 0.25;
    private double cGlobal = 0.25;
    private double energyWeight = 0.3; // weight for energy/variance term vs makespan
    private final Random rand = new Random(1337);

    // optional initial seed mapping (from RHO)
    private int[] seedMapping = null;
    // number of diverse particles to create by perturbing seed
    private int seedPerturbations = 6;

    public PSOAlgorithm() {}

    public PSOAlgorithm(int[] seedMapping) {
        if (seedMapping != null) this.seedMapping = seedMapping.clone();
    }

    @Override
    public int[] run(List<Cloudlet> cloudletList, List<Vm> vmList) {
        final int nC = cloudletList.size();
        final int nV = vmList.size();
        if (nC == 0 || nV == 0) return new int[0];

        // swarm structures
        List<int[]> swarm = new ArrayList<>();
        List<int[]> pBest = new ArrayList<>();
        double[] pBestFitness = new double[swarmSize];

        // initialize swarm: if seedMapping present, seed several perturbed particles
        for (int i = 0; i < swarmSize; i++) {
            int[] particle;
            if (seedMapping != null && i < seedPerturbations) {
                particle = perturb(seedMapping, nV, Math.max(1, nC / 10)); // small perturbation
            } else {
                particle = randomSolution(nC, nV);
            }
            swarm.add(particle);
            pBest.add(particle.clone());
            pBestFitness[i] = estimateFitness(particle, cloudletList, vmList);
        }

        // compute initial global best
        int[] gBest = pBest.get(0).clone();
        double gBestFitness = pBestFitness[0];
        for (int i = 1; i < swarmSize; i++) {
            if (pBestFitness[i] < gBestFitness) {
                gBestFitness = pBestFitness[i];
                gBest = pBest.get(i).clone();
            }
        }

        // main loop with decreasing inertia
        for (int iter = 0; iter < iterations; iter++) {
            double inertia = inertiaStart + (inertiaEnd - inertiaStart) * ((double) iter / Math.max(1, iterations - 1));
            // keep elitism: ensure gBest present as particle 0
            swarm.set(0, gBest.clone());

            for (int i = 0; i < swarmSize; i++) {
                int[] particle = swarm.get(i);

                // update each cloudlet assignment with probabilities
                for (int c = 0; c < nC; c++) {
                    double r = rand.nextDouble();
                    if (r < inertia) {
                        // keep current assignment (exploit)
                        continue;
                    }
                    r = rand.nextDouble();
                    if (r < cPersonal) {
                        particle[c] = pBest.get(i)[c];
                    } else if (r < cPersonal + cGlobal) {
                        particle[c] = gBest[c];
                    } else {
                        // random exploration (but with mutation bias)
                        int newVm = rand.nextInt(nV);
                        if (newVm == particle[c]) newVm = (newVm + 1) % nV;
                        particle[c] = newVm;
                    }
                }

                // swap-mutation (small chance) to maintain diversity
                if (rand.nextDouble() < 0.05) {
                    swapMutation(particle);
                }

                // evaluate updated particle
                double fit = estimateFitness(particle, cloudletList, vmList);
                if (fit < pBestFitness[i]) {
                    pBestFitness[i] = fit;
                    pBest.set(i, particle.clone());
                }
                if (fit < gBestFitness) {
                    gBestFitness = fit;
                    gBest = particle.clone();
                }
            }
        }

        return gBest;
    }

    @Override
    public String getName() {
        return (seedMapping != null) ? "PSO(seed)" : "PSO";
    }

    // ---------------- helpers ----------------

    private int[] randomSolution(int nC, int nV) {
        int[] sol = new int[nC];
        for (int i = 0; i < nC; i++) sol[i] = rand.nextInt(nV);
        return sol;
    }

    // perturb seed by changing 'k' random assignments
    private int[] perturb(int[] base, int nV, int k) {
        int[] sol = base.clone();
        for (int t = 0; t < k; t++) {
            int idx = rand.nextInt(sol.length);
            int newVm = rand.nextInt(nV);
            sol[idx] = newVm;
        }
        return sol;
    }

    private void swapMutation(int[] sol) {
        int a = rand.nextInt(sol.length);
        int b = rand.nextInt(sol.length);
        int tmp = sol[a]; sol[a] = sol[b]; sol[b] = tmp;
    }

    /**
     * Energy-aware estimator. Returns lower==better.
     * Combines:
     *  - makespan (primary)
     *  - load variance across VMs (proxy for energy inefficiency)
     *
     * score = (1 - energyWeight) * makespan + energyWeight * normalizedVariance
     */
    public double estimateFitness(int[] mapping, List<Cloudlet> cloudletList, List<Vm> vmList) {
        int nV = vmList.size();
        double[] load = new double[nV];
        for (int i = 0; i < mapping.length; i++) {
            int vmIdx = mapping[i];
            Cloudlet c = cloudletList.get(i);
            double length = (double) c.getCloudletLength();
            Vm v = vmList.get(vmIdx);
            double mips = v.getMips();
            int pes = v.getNumberOfPes();
            double exec = length / Math.max(1.0, mips * pes);
            load[vmIdx] += exec;
        }

        double makespan = 0.0;
        double sum = 0.0;
        for (double l : load) {
            makespan = Math.max(makespan, l);
            sum += l;
        }
        double avg = sum / nV;

        // variance (mean squared deviation)
        double var = 0.0;
        for (double l : load) var += (l - avg) * (l - avg);
        var /= nV;

        // normalize variance by (avg^2 + eps) to make scale comparable to makespan
        double normVar = var / (avg * avg + 1e-9);

        // combined score
        return (1.0 - energyWeight) * makespan + energyWeight * normVar;
    }

    // ---------------- setters / getters ----------------

    public void setSwarmSize(int s) { this.swarmSize = s; }
    public void setIterations(int it) { this.iterations = it; }
    public void setInertiaRange(double start, double end) { this.inertiaStart = start; this.inertiaEnd = end; }
    public void setCpersonal(double cp) { this.cPersonal = cp; }
    public void setCglobal(double cg) { this.cGlobal = cg; }
    public void setEnergyWeight(double w) { this.energyWeight = w; }
    public void setSeedMapping(int[] seed) { this.seedMapping = seed == null ? null : seed.clone(); }
    public void setSeedPerturbations(int s) { this.seedPerturbations = s; }
}