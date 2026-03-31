package simulation;

import org.cloudbus.cloudsim.Cloudlet;
import org.cloudbus.cloudsim.DatacenterBroker;

/**
 * A custom broker that schedules cloudlets based on a
 * predefined solution map from a metaheuristic algorithm.
 */
public class SchedulingBroker extends DatacenterBroker {

    private final int[] solutionMap;

    public SchedulingBroker(String name, int[] solutionMap) throws Exception {
        super(name);
        this.solutionMap = solutionMap;
    }

    /**
     * This method is overridden to enforce the schedule from the algorithm.
     */
    @Override
    protected void submitCloudlets() {
        if (getCloudletList() == null || getCloudletList().isEmpty()) {
            return; // Nothing to submit
        }

        for (Cloudlet cloudlet : getCloudletList()) {
            int cloudletId = cloudlet.getCloudletId();

            if (cloudletId >= solutionMap.length) {
                System.err.println("Error: Solution map is smaller than cloudlet list!");
                continue;
            }

            int vmId = solutionMap[cloudletId];

            if (vmId >= getVmList().size()) {
                System.err.println("Error: VM ID " + vmId + " from solution map is invalid!");
                continue;
            }

            // Bind the cloudlet to the specific VM from the solution
            bindCloudletToVm(cloudletId, vmId);
        }
    }
}