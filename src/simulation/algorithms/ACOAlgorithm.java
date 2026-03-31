package simulation.algorithms;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.cloudbus.cloudsim.Cloudlet;
import org.cloudbus.cloudsim.Vm;
import simulation.fitness.FitnessCalculator;

/**
 * Lightweight discrete ACO for cloudlet->vm mapping.
 * This implementation estimates execution times instead of simulating
 * CloudSim for each candidate (much faster for experiments).
 */
public class ACOAlgorithm implements Algorithm {
    private int ants = 50;         // number of ants
    private int iterations = 100;  // number of iterations
    private double alpha = 1.0;    // pheromone importance
    private double beta = 2.0;     // heuristic importance
    private double evaporation = 0.4;
    private double initialPheromone = 1.0;

    private FitnessCalculator fitnessCalculator = new FitnessCalculator();
    private Random rand = new Random(42);

    public ACOAlgorithm() {}

    @Override
    public int[] run(List<Cloudlet> cloudletList, List<Vm> vmList) {
        int nC = cloudletList.size();
        int nV = vmList.size();
        if (nC == 0 || nV == 0) return new int[0];

        // pheromone[cloudletIndex][vmIndex]
        double[][] pheromone = new double[nC][nV];
        for (int i = 0; i < nC; i++) for (int j = 0; j < nV; j++) pheromone[i][j] = initialPheromone;

        // heuristic: inverse of expected execution time (use vm MIPS)
        double[][] heuristic = new double[nC][nV];
        for (int i = 0; i < nC; i++) {
            Cloudlet c = cloudletList.get(i);
            double length = (double) c.getCloudletLength();
            for (int j = 0; j < nV; j++) {
                Vm v = vmList.get(j);
                double mips = v.getMips();
                double expectedTime = Math.max(1e-9, length / (mips * v.getNumberOfPes()));
                heuristic[i][j] = 1.0 / expectedTime;
            }
        }

        int[] globalBest = new int[nC];
        double globalBestFitness = Double.MAX_VALUE;

        // main loop
        for (int iter = 0; iter < iterations; iter++) {
            List<int[]> antSolutions = new ArrayList<>();
            List<Double> antFitness = new ArrayList<>();

            // each ant builds a solution
            for (int a = 0; a < ants; a++) {
                int[] sol = new int[nC];
                for (int i = 0; i < nC; i++) {
                    // compute selection probabilities for cloudlet i across all VMs
                    double[] probs = new double[nV];
                    double sum = 0.0;
                    for (int j = 0; j < nV; j++) {
                        double tau = Math.pow(pheromone[i][j], alpha);
                        double eta = Math.pow(heuristic[i][j], beta);
                        probs[j] = tau * eta;
                        sum += probs[j];
                    }
                    // roulette wheel selection
                    double r = rand.nextDouble() * sum;
                    double acc = 0.0;
                    int chosen = 0;
                    for (int j = 0; j < nV; j++) {
                        acc += probs[j];
                        if (acc >= r) { chosen = j; break; }
                    }
                    sol[i] = chosen;
                }

                // evaluate solution using estimator (no CloudSim run here)
                double fitness = estimateFitness(sol, cloudletList, vmList);
                antSolutions.add(sol);
                antFitness.add(fitness);

                if (fitness < globalBestFitness) {
                    globalBestFitness = fitness;
                    globalBest = sol.clone();
                }
            }

            // pheromone evaporation
            for (int i = 0; i < nC; i++) for (int j = 0; j < nV; j++) pheromone[i][j] *= (1.0 - evaporation);

            // pheromone update proportional to solution quality (lower fitness -> more pheromone)
            for (int a = 0; a < antSolutions.size(); a++) {
                int[] sol = antSolutions.get(a);
                double fit = antFitness.get(a);
                double deposit = 1.0 / (1.0 + fit); // avoid div by zero
                for (int i = 0; i < nC; i++) {
                    int vmIdx = sol[i];
                    pheromone[i][vmIdx] += deposit;
                }
            }
        }

        return globalBest;
    }

    private double estimateFitness(int[] mapping, List<Cloudlet> cloudletList, List<Vm> vmList) {
        // Simple estimator: compute makespan (max total processing time on any VM)
        int nV = vmList.size();
        double[] load = new double[nV];
        for (int i = 0; i < mapping.length; i++) {
            int vmIdx = mapping[i];
            Cloudlet c = cloudletList.get(i);
            double length = (double) c.getCloudletLength();
            Vm v = vmList.get(vmIdx);
            double mips = v.getMips();
            double exec = length / (mips * v.getNumberOfPes());
            load[vmIdx] += exec;
        }
        double makespan = 0.0;
        for (double l : load) if (l > makespan) makespan = l;

        // also include average response (approx) as mean exec time
        double sumExec = 0.0; for (double l : load) sumExec += l;
        double avgResponse = sumExec / Math.max(1, mapping.length);

        // weighted combined fitness (lower better)
        double fitness = makespan * 0.7 + avgResponse * 0.3;
        return fitness;
    }

    @Override
    public String getName() { return "ACO"; }
}
