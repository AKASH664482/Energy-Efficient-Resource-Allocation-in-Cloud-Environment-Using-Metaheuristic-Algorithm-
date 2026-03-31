package simulation.core;

import java.util.List;

import org.cloudbus.cloudsim.Cloudlet;
import org.cloudbus.cloudsim.DatacenterBroker;
import org.cloudbus.cloudsim.Vm;

/**
 * Custom Scheduling Broker for CloudSim 3.0.3
 * Works with classic CloudSim (no brokers package).
 */
public class SchedulingBroker extends DatacenterBroker {

    public SchedulingBroker(String name) throws Exception {
        super(name);
    }

    /**
     * Apply mapping returned by algorithm: mapping[cloudletIndex] = vmIndex
     * Binds cloudlets to VMs before the simulation starts.
     */
    public void bindMapping(List<Cloudlet> cloudletList, List<Vm> vmList, int[] mapping) {
        for (int i = 0; i < cloudletList.size(); i++) {
            int vmIndex = mapping[i];
            if (vmIndex < 0 || vmIndex >= vmList.size()) {
                vmIndex = 0; // safety fallback
            }
            bindCloudletToVm(cloudletList.get(i).getCloudletId(), vmList.get(vmIndex).getId());
        }
    }
}