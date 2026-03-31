package simulation.metrics;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.cloudbus.cloudsim.Cloudlet;
import org.cloudbus.cloudsim.Vm;

/**
 * MetricsCalculator computes QoS metrics:
 * - makespan
 * - average response time
 * - cost (estimated using costPerSecond)
 * - throughput (cloudlets per second)
 * - energy (approximate using a linear host power model)
 *
 * Notes:
 * - All values are estimated from finished cloudlets and VM properties.
 * - Energy and cost are approximations when CloudSim power/cost models are not used.
 */
public class MetricsCalculator {

    /**
     * Makespan: finish time of latest cloudlet
     */
    public double makespan(List<Cloudlet> cloudlets) {
        double max = 0;
        for (Cloudlet c : cloudlets) {
            max = Math.max(max, c.getFinishTime());
        }
        return max;
    }

    /**
     * Average response time: finish - start averaged over cloudlets
     */
    public double responseTime(List<Cloudlet> cloudlets) {
        double sum = 0;
        for (Cloudlet c : cloudlets) {
            double start = c.getExecStartTime();
            double finish = c.getFinishTime();
            sum += Math.max(0.0, finish - start);
        }
        return cloudlets.isEmpty() ? 0 : sum / cloudlets.size();
    }

    /**
     * Average waiting time: start - submission (if submission time available)
     */
    public double avgWaitingTime(List<Cloudlet> cloudlets) {
        double sum = 0;
        int count = 0;
        for (Cloudlet c : cloudlets) {
            try {
                double submit = c.getSubmissionTime(); // present in CloudSim 3.x
                double start = c.getExecStartTime();
                sum += Math.max(0.0, start - submit);
                count++;
            } catch (NoSuchMethodError | AbstractMethodError ex) {
                // if submissionTime method is not available in this CloudSim fork, skip
                return 0.0;
            }
        }
        return count == 0 ? 0.0 : sum / count;
    }

    /**
     * Estimated cost:
     * - Uses a datacenter-level costPerSecond (double).
     * - Sum over cloudlets: runtime_seconds * costPerSecond
     */
    public double cost(List<Cloudlet> cloudlets, double costPerSecond) {
        double total = 0.0;
        for (Cloudlet c : cloudlets) {
            double start = c.getExecStartTime();
            double finish = c.getFinishTime();
            double runtime = Math.max(0.0, finish - start);
            total += runtime * costPerSecond;
        }
        return total;
    }

    /**
     * Throughput: number of finished cloudlets divided by makespan (cloudlets per second).
     * If makespan is 0 (very small), return cloudlets count.
     */
    public double throughput(List<Cloudlet> cloudlets) {
        double m = makespan(cloudlets);
        if (m <= 0.0) return cloudlets.size();
        return ((double) cloudlets.size()) / m;
    }

    /**
     * Approximate energy (in Joules).
     *
     * Parameters:
     * - vmList: list of VMs used in the simulation (must contain the same VMs bound to cloudlets)
     * - cloudlets: finished cloudlets
     * - idlePower: host idle power in watts
     * - maxPower: host max power in watts
     */
    public double energy(List<Vm> vmList, List<Cloudlet> cloudlets, double idlePower, double maxPower) {
        if (vmList.isEmpty() || cloudlets.isEmpty()) return 0.0;

        double makespan = makespan(cloudlets);
        if (makespan <= 0) return 0.0;

        // 1) compute total execution time per VM (sum of (finish-start) for cloudlets mapped to that VM)
        Map<Integer, Double> vmExecTime = new HashMap<>();
        for (Vm v : vmList) vmExecTime.put(v.getId(), 0.0);

        for (Cloudlet c : cloudlets) {
            int vmId = c.getVmId();
            double start = c.getExecStartTime();
            double finish = c.getFinishTime();
            double runtime = Math.max(0.0, finish - start);
            vmExecTime.put(vmId, vmExecTime.getOrDefault(vmId, 0.0) + runtime);
        }

        // 2) map VMs to hosts. Prefer v.getHost() if available, otherwise assume unique host per VMId/hostless fallback
        Map<Integer, Integer> vmToHost = new HashMap<>(); // vmId -> hostId
        for (Vm v : vmList) {
            if (v.getHost() != null) {
                vmToHost.put(v.getId(), v.getHost().getId());
            } else {
                vmToHost.put(v.getId(), v.getId());
            }
        }

        // 3) aggregate exec time per host
        Map<Integer, Double> hostExecTime = new HashMap<>(); // hostId -> seconds of CPU time executed
        for (Map.Entry<Integer, Double> e : vmExecTime.entrySet()) {
            int vmId = e.getKey();
            double exec = e.getValue();
            int hostId = vmToHost.getOrDefault(vmId, vmId);
            hostExecTime.put(hostId, hostExecTime.getOrDefault(hostId, 0.0) + exec);
        }

        // 4) compute energy per host using linear model and makespan as time window
        double totalEnergyJoules = 0.0;
        for (Map.Entry<Integer, Double> e : hostExecTime.entrySet()) {
            double hostCpuTime = e.getValue(); // seconds
            double activeFraction = Math.min(1.0, hostCpuTime / makespan);
            double avgPower = idlePower + activeFraction * (maxPower - idlePower); // watts
            double energy = avgPower * makespan; // watt-seconds = joules
            totalEnergyJoules += energy;
        }

        return totalEnergyJoules;
    }
}