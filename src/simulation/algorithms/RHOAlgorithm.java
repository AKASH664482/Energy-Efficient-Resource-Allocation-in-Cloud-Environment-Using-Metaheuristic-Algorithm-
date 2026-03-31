package simulation.algorithms;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.cloudbus.cloudsim.Cloudlet;
import org.cloudbus.cloudsim.Vm;

/**
 * RHOAlgorithm - Randomized Hill-climbing with Opportunistic restarts (lightweight)
 *
 * Produces a discrete mapping: cloudletIndex -> vmIndex
 * Uses a cheap estimator (based on cloudlet length and VM MIPS) to evaluate mappings,
 * so it doesn't run CloudSim for each candidate (fast to iterate).
 *
 * Tuning knobs: population, iterations, localSteps, restartProb.
 */
public class RHOAlgorithm implements Algorithm {
    private int population = 20;
    private int iterations = 200;
    private int localSteps = 40;
    private double restartProb = 0.05;
    private double randomAcceptProb = 0.01; // tiny chance to accept worse neighbor (escape)

    private final Random rand = new Random(12345);

    public RHOAlgorithm() {}

    @Override
    public int[] run(List<Cloudlet> cloudletList, List<Vm> vmList) {
        int nC = cloudletList.size();
        int nV = vmList.size();
        if (nC == 0 || nV == 0) return new int[0];

        // build initial population (random + one greedy)
        List<int[]> pop = new ArrayList<>();
        for (int p = 0; p < population; p++) pop.add(randomSolution(nC, nV));
        pop.add(greedySolution(cloudletList, vmList)); // add greedy seed

        // evaluate initial population
        double[] fitness = new double[pop.size()];
        for (int i = 0; i < pop.size(); i++) fitness[i] = estimateFitness(pop.get(i), cloudletList, vmList);

        // track global best
        int[] globalBest = pop.get(0).clone();
        double globalBestFitness = fitness[0];
        for (int i = 1; i < pop.size(); i++) {
            if (fitness[i] < globalBestFitness) {
                globalBestFitness = fitness[i];
                globalBest = pop.get(i).clone();
            }
        }

        // main loop
        for (int iter = 0; iter < iterations; iter++) {
            for (int idx = 0; idx < pop.size(); idx++) {
                int[] sol = pop.get(idx);
                double solFit = fitness[idx];

                // local hill-climb moves
                for (int s = 0; s < localSteps; s++) {
                    int[] neighbor = neighborSolution(sol, nV);
                    double nf = estimateFitness(neighbor, cloudletList, vmList);
                    if (nf < solFit || rand.nextDouble() < randomAcceptProb) {
                        sol = neighbor;
                        solFit = nf;
                    }
                }

                // occasional random restart to escape basins
                if (rand.nextDouble() < restartProb) {
                    sol = randomSolution(nC, nV);
                    solFit = estimateFitness(sol, cloudletList, vmList);
                }

                // update population and fitness
                pop.set(idx, sol);
                fitness[idx] = solFit;

                // update global best
                if (solFit < globalBestFitness) {
                    globalBestFitness = solFit;
                    globalBest = sol.clone();
                }
            }
        }

        return globalBest;
    }

    @Override
    public String getName() { return "RHO"; }

    // -------------------- helpers --------------------

    private int[] randomSolution(int nC, int nV) {
        int[] sol = new int[nC];
        for (int i = 0; i < nC; i++) sol[i] = rand.nextInt(nV);
        return sol;
    }

    private int[] greedySolution(List<Cloudlet> cloudletList, List<Vm> vmList) {
        // assign each cloudlet to the VM with largest MIPS (simple greedy baseline)
        int nC = cloudletList.size();
        int nV = vmList.size();
        int[] sol = new int[nC];
        int bestVm = 0;
        double bestMips = -1;
        for (int j = 0; j < nV; j++) {
            double m = vmList.get(j).getMips();
            if (m > bestMips) { bestMips = m; bestVm = j; }
        }
        for (int i = 0; i < nC; i++) sol[i] = bestVm;
        return sol;
    }

    private int[] neighborSolution(int[] sol, int nV) {
        // make a shallow-copy neighbor by changing assignment of 1..k cloudlets
        int[] nb = sol.clone();
        // flip 1 or 2 assignments randomly
        int flips = 1 + rand.nextInt(2);
        for (int f = 0; f < flips; f++) {
            int idx = rand.nextInt(nb.length);
            int newVm = rand.nextInt(nV);
            // avoid trivial no-op
            if (nb[idx] == newVm) newVm = (newVm + 1) % nV;
            nb[idx] = newVm;
        }
        return nb;
    }

    private double estimateFitness(int[] mapping, List<Cloudlet> cloudletList, List<Vm> vmList) {
        // Estimator similar to ACO: compute makespan (max load) and average exec time
        int nV = vmList.size();
        double[] load = new double[nV];
        for (int i = 0; i < mapping.length; i++) {
            int vmIdx = mapping[i];
            Cloudlet c = cloudletList.get(i);
            double length = (double) c.getCloudletLength();
            Vm v = vmList.get(vmIdx);
            double mips = v.getMips();
            // number of PEs per vm (cloudsim VMs report number of PEs via getNumberOfPes())
            int pes = v.getNumberOfPes();
            double exec = length / Math.max(1.0, mips * pes);
            load[vmIdx] += exec;
        }
        double makespan = 0.0;
        double sumExec = 0.0;
        for (double l : load) {
            if (l > makespan) makespan = l;
            sumExec += l;
        }
        double avgExec = sumExec / Math.max(1, mapping.length);

        // weighted fitness: lower is better
        return 0.7 * makespan + 0.3 * avgExec;
    }
}