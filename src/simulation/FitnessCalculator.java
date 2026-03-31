package simulation;

import java.util.List;
import org.cloudbus.cloudsim.Cloudlet;
import org.cloudbus.cloudsim.Vm;
import org.cloudbus.cloudsim.Host;

/**
 * Calculates the fitness of a given solution (a schedule map).
 * Estimates QoS metrics (Makespan, Cost, Energy) without using PowerModel.
 */
public class FitnessCalculator {

    private final List<Cloudlet> cloudletList;
    private final List<Vm> vmList;
    private final List<Host> hostList;

    public FitnessCalculator(List<Cloudlet> cloudletList, List<Vm> vmList, List<Host> hostList) {
        this.cloudletList = cloudletList;
        this.vmList = vmList;
        this.hostList = hostList;
    }

    /**
     * Main Fitness Function combining makespan, cost, and energy.
     */
    public double calculateFitness(int[] solutionMap) {
        double makespan = calculateMakespan(solutionMap);
        double cost = calculateCost(solutionMap, makespan);
        double energy = calculateEnergy(solutionMap, makespan);

        // Normalize (simple scaling)
        double normMakespan = makespan / 1000.0;
        double normCost = cost / 1000.0;
        double normEnergy = energy / 10000.0;

        double w1 = 0.4; // Makespan weight
        double w2 = 0.3; // Cost weight
        double w3 = 0.3; // Energy weight

        return (w1 * normMakespan) + (w2 * normCost) + (w3 * normEnergy);
    }

    /**
     * Calculates makespan (max completion time across VMs)
     */
    private double calculateMakespan(int[] solutionMap) {
        double[] vmFinishTime = new double[vmList.size()];

        for (int i = 0; i < cloudletList.size(); i++) {
            int vmId = solutionMap[cloudletList.get(i).getCloudletId()];
            Cloudlet cloudlet = cloudletList.get(i);
            Vm vm = vmList.get(vmId);

            double executionTime = cloudlet.getCloudletLength() / vm.getMips();
            vmFinishTime[vmId] += executionTime;
        }

        double maxFinishTime = 0.0;
        for (double t : vmFinishTime)
            if (t > maxFinishTime)
                maxFinishTime = t;

        return maxFinishTime;
    }

    /**
     * Calculates cost = sum of (VM runtime * cost per second)
     */
    private double calculateCost(int[] solutionMap, double makespan) {
        double totalCost = 0.0;
        boolean[] vmUsed = new boolean[vmList.size()];

        for (int vmId : solutionMap)
            vmUsed[vmId] = true;

        for (int i = 0; i < vmList.size(); i++)
            if (vmUsed[i])
                totalCost += Constants.VM_COST_PER_SEC * makespan;

        return totalCost;
    }

    /**
     * Simplified energy estimation (no PowerModel)
     * Energy = Base power per host * utilization * makespan
     */
    private double calculateEnergy(int[] solutionMap, double makespan) {
        double totalEnergy = 0.0;
        boolean[] hostUsed = new boolean[hostList.size()];

        // Mark used hosts
        for (int vmId : solutionMap) {
            int hostId = vmList.get(vmId).getHost().getId();
            hostUsed[hostId] = true;
        }

        // Estimate: assume each host uses 200W at 50% load
        final double BASE_POWER = 200.0;  // Watts
        final double UTILIZATION = 0.5;   // 50%

        for (int i = 0; i < hostList.size(); i++) {
            if (hostUsed[i]) {
                double power = BASE_POWER * UTILIZATION;
                totalEnergy += power * makespan; // Joules (W * sec)
            }
        }

        // Convert to kWh
        return totalEnergy / (3600.0 * 1000.0);
    }
}
