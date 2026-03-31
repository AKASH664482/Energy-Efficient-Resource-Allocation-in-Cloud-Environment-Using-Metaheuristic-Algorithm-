package simulation.core;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedList;
import java.util.List;

import org.cloudbus.cloudsim.Cloudlet;
import org.cloudbus.cloudsim.Datacenter;
import org.cloudbus.cloudsim.DatacenterCharacteristics;
import org.cloudbus.cloudsim.Host;
import org.cloudbus.cloudsim.Pe;
import org.cloudbus.cloudsim.Storage;
import org.cloudbus.cloudsim.Vm;
import org.cloudbus.cloudsim.core.CloudSim;
import org.cloudbus.cloudsim.provisioners.PeProvisionerSimple;
import org.cloudbus.cloudsim.provisioners.RamProvisionerSimple;
import org.cloudbus.cloudsim.provisioners.BwProvisionerSimple;
import org.cloudbus.cloudsim.VmAllocationPolicySimple;
import org.cloudbus.cloudsim.VmSchedulerTimeShared;
import org.cloudbus.cloudsim.CloudletSchedulerTimeShared;
import org.cloudbus.cloudsim.UtilizationModelFull;

import simulation.algorithms.ACOAlgorithm;
import simulation.algorithms.Algorithm;
import simulation.metrics.MetricsCalculator;

/**
 * CloudSim 3.x compatible SimulationRunner
 * Uses ACO to schedule cloudlets across VMs
 */
public class SimulationRunner {

    public static void main(String[] args) throws Exception {
        // 1) Initialize CloudSim
        int numUsers = 1;
        Calendar calendar = Calendar.getInstance();
        boolean traceFlag = false;
        CloudSim.init(numUsers, calendar, traceFlag);

        // 2) Create Datacenter
        Datacenter datacenter0 = createDatacenter("Datacenter_0");

        // 3) Create Broker
        SchedulingBroker broker = new SchedulingBroker("ACO_Broker");
        int brokerId = broker.getId();

        // 4) Create VMs and submit to broker
        List<Vm> vmList = createVms(brokerId);
        broker.submitVmList(vmList);

        // 5) Create Cloudlets and submit to broker
        List<Cloudlet> cloudletList = createCloudlets(brokerId);
        for (Cloudlet c : cloudletList) c.setUserId(brokerId);
        broker.submitCloudletList(cloudletList);

        // 6) Run ACO to compute mapping (cloudletIndex -> vmIndex)
        Algorithm aco = new ACOAlgorithm();
        int[] mapping = aco.run(cloudletList, vmList);

        // 7) Bind cloudlets to VMs using the mapping
        broker.bindMapping(cloudletList, vmList, mapping);

        // 8) Start simulation
        CloudSim.startSimulation();

        // 9) Stop simulation
        CloudSim.stopSimulation();

        // 10) Collect results
        @SuppressWarnings("unchecked")
        List<Cloudlet> finishedCloudlets = (List<Cloudlet>) (List<?>) broker.getCloudletReceivedList();

        // 11) Compute metrics
        MetricsCalculator metrics = new MetricsCalculator();

        // choose a costPerSecond for your cost model (example)
        double costPerSecond = 0.05;

        System.out.println("\n=== ACO Scheduling Results ===");
        System.out.println("Algorithm: " + aco.getName());
        System.out.println("Makespan: " + metrics.makespan(finishedCloudlets));
        System.out.println("Avg Response Time: " + metrics.responseTime(finishedCloudlets));
        System.out.println("Avg Waiting Time: " + metrics.avgWaitingTime(finishedCloudlets));
        System.out.println("Total Cost: " + metrics.cost(finishedCloudlets, costPerSecond));
        System.out.println("Throughput (cloudlets/sec): " + metrics.throughput(finishedCloudlets));
        System.out.println("Estimated Energy (J): " + metrics.energy(vmList, finishedCloudlets, 100.0, 200.0));

        System.out.println("\nCloudlet -> VM mapping:");
        for (int i = 0; i < mapping.length; i++) {
            System.out.println("Cloudlet " + i + " -> VM " + mapping[i]);
        }

        System.out.println("\nSimulation completed successfully!");
    }

    // ---------------------- Datacenter setup ----------------------

    private static Datacenter createDatacenter(String name) throws Exception {
        List<Pe> peList = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            peList.add(new Pe(i, new PeProvisionerSimple(10000))); // 10,000 MIPS per PE
        }

        int hostId = 0;
        int ram = 2048; // MB
        long storage = 100000; // MB
        long bw = 10000; // bandwidth

        List<Host> hostList = new ArrayList<>();
        Host host = new Host(
                hostId,
                new RamProvisionerSimple(ram),
                new BwProvisionerSimple(bw),
                storage,
                peList,
                new VmSchedulerTimeShared(peList)
        );
        hostList.add(host);

        String arch = "x86";
        String os = "Linux";
        String vmm = "Xen";
        double timeZone = 10.0;
        double cost = 3.0;
        double costPerMem = 0.05;
        double costPerStorage = 0.001;
        double costPerBw = 0.0;

        // NOTE: your CloudSim source expects DatacenterCharacteristics(..., double cost, double costPerMem, double costPerStorage, double costPerBw)
        DatacenterCharacteristics characteristics = new DatacenterCharacteristics(
                arch, os, vmm, hostList, timeZone, cost, costPerMem, costPerStorage, costPerBw
        );

        LinkedList<Storage> storageList = new LinkedList<>();
        return new Datacenter(name, characteristics,
                new VmAllocationPolicySimple(hostList), storageList, 0);
    }

    // ---------------------- VM setup ----------------------

    private static List<Vm> createVms(int brokerId) {
        List<Vm> vms = new ArrayList<>();
        String vmm = "Xen";

        // NOTE: CloudSim 3.x Vm signature used here:
        // Vm(int id, int userId, double mips, int numberOfPes, int ram, long bw, long size, String vmm, CloudletScheduler scheduler)
        vms.add(new Vm(0, brokerId, 1000.0, 1, 512, 1000L, 10000L, vmm, new CloudletSchedulerTimeShared()));
        vms.add(new Vm(1, brokerId, 2000.0, 1, 1024, 1000L, 10000L, vmm, new CloudletSchedulerTimeShared()));
        vms.add(new Vm(2, brokerId, 1500.0, 1, 512, 1000L, 10000L, vmm, new CloudletSchedulerTimeShared()));
        vms.add(new Vm(3, brokerId, 2500.0, 1, 2048, 1000L, 10000L, vmm, new CloudletSchedulerTimeShared()));

        return vms;
    }

    // ---------------------- Cloudlet setup ----------------------

    private static List<Cloudlet> createCloudlets(int userId) {
        List<Cloudlet> list = new ArrayList<>();
        UtilizationModelFull utilizationModel = new UtilizationModelFull();

        for (int i = 0; i < 10; i++) {
            int id = i;
            long length = 10000L + i * 2000L;
            int pes = 1;
            long fileSize = 300L;
            long outputSize = 300L;

            Cloudlet cloudlet = new Cloudlet(id, length, pes, fileSize, outputSize,
                    utilizationModel, utilizationModel, utilizationModel);

            cloudlet.setUserId(userId);
            list.add(cloudlet);
        }

        return list;
    }
}