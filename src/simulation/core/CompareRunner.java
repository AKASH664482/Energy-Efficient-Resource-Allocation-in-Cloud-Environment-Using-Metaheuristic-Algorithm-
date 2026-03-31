package simulation.core;

import java.io.FileWriter;
import java.io.PrintWriter;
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
import org.cloudbus.cloudsim.UtilizationModelFull;
import org.cloudbus.cloudsim.Vm;
import org.cloudbus.cloudsim.core.CloudSim;
import org.cloudbus.cloudsim.provisioners.BwProvisionerSimple;
import org.cloudbus.cloudsim.provisioners.PeProvisionerSimple;
import org.cloudbus.cloudsim.provisioners.RamProvisionerSimple;
import org.cloudbus.cloudsim.VmAllocationPolicySimple;
import org.cloudbus.cloudsim.VmSchedulerTimeShared;
import org.cloudbus.cloudsim.CloudletSchedulerTimeShared;

import simulation.algorithms.ACOAlgorithm;
import simulation.algorithms.Algorithm;
import simulation.algorithms.RHOAlgorithm;
import simulation.algorithms.RHOPSOAlgorithm;
import simulation.metrics.MetricsCalculator;

/**
 * CompareRunner (aggregated):
 * - runs each algorithm for many trials
 * - uses larger instance sizes by default
 * - writes aggregated (mean,std) results to results_aggregated.csv
 */
public class CompareRunner {

    public static void main(String[] args) throws Exception {
        // Experiment parameters - tune these
        final int trials = 10;                // number of independent trials per algorithm
        final int numCloudlets = 100;         // increased problem size (was 10)
        final int numVms = 8;                 // increased number of VMs (was 4)
        final double costPerSecond = 0.05;
        final double idlePower = 100.0;       // watts
        final double maxPower = 200.0;        // watts

        // algorithms to compare
        List<Algorithm> algorithms = new ArrayList<>();
        algorithms.add(new ACOAlgorithm());
        algorithms.add(new RHOAlgorithm());
        algorithms.add(new RHOPSOAlgorithm());

        // CSV header for aggregated results
        try (PrintWriter out = new PrintWriter(new FileWriter("results_aggregated.csv"))) {
            out.println("algorithm,trials,numCloudlets,numVms,"
                    + "mean_makespan,std_makespan,"
                    + "mean_response,std_response,"
                    + "mean_cost,std_cost,"
                    + "mean_energy,std_energy,"
                    + "mean_throughput,std_throughput");

            // run each algorithm
            for (Algorithm alg : algorithms) {
                System.out.println("\n=== Running algorithm: " + alg.getName() + " ===");

                // accumulate metrics across trials
                double sumMakespan = 0.0, sumsqMakespan = 0.0;
                double sumResponse = 0.0, sumsqResponse = 0.0;
                double sumCost = 0.0, sumsqCost = 0.0;
                double sumEnergy = 0.0, sumsqEnergy = 0.0;
                double sumThr = 0.0, sumsqThr = 0.0;

                for (int t = 0; t < trials; t++) {
                    System.out.printf("Algorithm=%s trial %d/%d%n", alg.getName(), t + 1, trials);
                    Result r = runOne(alg, numCloudlets, numVms, costPerSecond, idlePower, maxPower, t);

                    // accumulate
                    sumMakespan += r.makespan; sumsqMakespan += r.makespan * r.makespan;
                    sumResponse += r.responseTime; sumsqResponse += r.responseTime * r.responseTime;
                    sumCost += r.cost; sumsqCost += r.cost * r.cost;
                    sumEnergy += r.energy; sumsqEnergy += r.energy * r.energy;
                    sumThr += r.throughput; sumsqThr += r.throughput * r.throughput;
                }

                // compute mean and std-dev
                double meanMakespan = sumMakespan / trials;
                double stdMakespan = Math.sqrt(Math.max(0.0, sumsqMakespan / trials - meanMakespan * meanMakespan));

                double meanResponse = sumResponse / trials;
                double stdResponse = Math.sqrt(Math.max(0.0, sumsqResponse / trials - meanResponse * meanResponse));

                double meanCost = sumCost / trials;
                double stdCost = Math.sqrt(Math.max(0.0, sumsqCost / trials - meanCost * meanCost));

                double meanEnergy = sumEnergy / trials;
                double stdEnergy = Math.sqrt(Math.max(0.0, sumsqEnergy / trials - meanEnergy * meanEnergy));

                double meanThr = sumThr / trials;
                double stdThr = Math.sqrt(Math.max(0.0, sumsqThr / trials - meanThr * meanThr));

                // print summary
                System.out.printf("== Summary %s ==%n", alg.getName());
                System.out.printf("makespan: mean=%.4f std=%.4f%n", meanMakespan, stdMakespan);
                System.out.printf("response: mean=%.4f std=%.4f%n", meanResponse, stdResponse);
                System.out.printf("cost: mean=%.4f std=%.4f%n", meanCost, stdCost);
                System.out.printf("energy: mean=%.4f std=%.4f%n", meanEnergy, stdEnergy);
                System.out.printf("throughput: mean=%.6f std=%.6f%n", meanThr, stdThr);

                // write CSV line
                out.printf("%s,%d,%d,%d,%.6f,%.6f,%.6f,%.6f,%.6f,%.6f,%.6f,%.6f,%.6f,%.6f%n",
                        alg.getName(), trials, numCloudlets, numVms,
                        meanMakespan, stdMakespan,
                        meanResponse, stdResponse,
                        meanCost, stdCost,
                        meanEnergy, stdEnergy,
                        meanThr, stdThr);
                out.flush();
            }
        }

        System.out.println("\nAll aggregated experiments finished. Results written to results_aggregated.csv");
    }

    /**
     * runOne: runs a single trial for the given algorithm using fresh CloudSim state.
     * The 'trialSeed' parameter is forwarded to createCloudlets to vary the workload across trials.
     */
    private static Result runOne(Algorithm alg, int numCloudlets, int numVms,
                                 double costPerSecond, double idlePower, double maxPower,
                                 int trialSeed) throws Exception {
        // initialize CloudSim per trial
        CloudSim.init(1, Calendar.getInstance(), false);

        // datacenter
        Datacenter datacenter = createDatacenter("DC-" + alg.getName());

        // broker
        SchedulingBroker broker = new SchedulingBroker(alg.getName() + "_broker_" + trialSeed);
        int brokerId = broker.getId();

        // vms & cloudlets
        List<Vm> vmList = createVms(brokerId, numVms);
        List<Cloudlet> cloudletList = createCloudlets(brokerId, numCloudlets, trialSeed);

        // submit
        broker.submitVmList(vmList);
        for (Cloudlet c : cloudletList) c.setUserId(brokerId);
        broker.submitCloudletList(cloudletList);

        // run algorithm -> mapping
        int[] mapping = alg.run(cloudletList, vmList);

        // bind mapping and simulate
        broker.bindMapping(cloudletList, vmList, mapping);

        CloudSim.startSimulation();
        CloudSim.stopSimulation();

        @SuppressWarnings("unchecked")
        List<Cloudlet> finished = (List<Cloudlet>) (List<?>) broker.getCloudletReceivedList();

        // metrics
        MetricsCalculator metrics = new MetricsCalculator();
        double makespan = metrics.makespan(finished);
        double response = metrics.responseTime(finished);
        double cost = metrics.cost(finished, costPerSecond);
        double throughput = metrics.throughput(finished);
        double energy = metrics.energy(vmList, finished, idlePower, maxPower);

        return new Result(makespan, response, cost, energy, throughput);
    }

    // -------------------- helpers to create datacenter / vms / cloudlets --------------------

    private static Datacenter createDatacenter(String name) throws Exception {
        List<Pe> peList = new ArrayList<>();
        for (int i = 0; i < 8; i++) peList.add(new Pe(i, new PeProvisionerSimple(10000)));

        int ram = 32768;
        long storage = 100_000L;
        long bw = 10_000L;

        List<Host> hostList = new ArrayList<>();
        Host host = new Host(0, new RamProvisionerSimple(ram), new BwProvisionerSimple(bw),
                storage, peList, new VmSchedulerTimeShared(peList));
        hostList.add(host);

        String arch = "x86";
        String os = "Linux";
        String vmm = "Xen";
        double timeZone = 10.0;
        double cost = 3.0;
        double costPerMem = 0.05;
        double costPerStorage = 0.001;
        double costPerBw = 0.0;

        DatacenterCharacteristics characteristics = new DatacenterCharacteristics(
                arch, os, vmm, hostList, timeZone, cost, costPerMem, costPerStorage, costPerBw
        );

        LinkedList<Storage> storageList = new LinkedList<>();
        return new Datacenter(name, characteristics, new VmAllocationPolicySimple(hostList), storageList, 0);
    }

    private static List<Vm> createVms(int brokerId, int numVms) {
        List<Vm> vms = new ArrayList<>();
        String vmm = "Xen";
        // spread MIPS across VMs to create heterogeneity
        for (int i = 0; i < numVms; i++) {
            double mips = 1000.0 + i * 500.0; // 1000, 1500, 2000, ...
            int ram = 1024 + i * 256;
            long bw = 1000L;
            long size = 10_000L;
            vms.add(new Vm(i, brokerId, mips, 1, ram, bw, size, vmm, new CloudletSchedulerTimeShared()));
        }
        return vms;
    }

    private static List<Cloudlet> createCloudlets(int userId, int numCloudlets, int trialSeed) {
        List<Cloudlet> list = new ArrayList<>();
        UtilizationModelFull util = new UtilizationModelFull();

        // create cloudlets with varying lengths; trialSeed affects pattern to produce varied workloads
        for (int i = 0; i < numCloudlets; i++) {
            int id = i;
            long base = 10_000L + (i % 5) * 2_000L;
            long length = base + (trialSeed * 97L) % 5000L; // vary slightly per trial
            int pes = 1;
            long fileSize = 300L;
            long outputSize = 300L;
            Cloudlet c = new Cloudlet(id, length, pes, fileSize, outputSize, util, util, util);
            c.setUserId(userId);
            list.add(c);
        }
        return list;
    }

    // simple holder
    private static class Result {
        double makespan, responseTime, cost, energy, throughput;
        Result(double makespan, double responseTime, double cost, double energy, double throughput) {
            this.makespan = makespan;
            this.responseTime = responseTime;
            this.cost = cost;
            this.energy = energy;
            this.throughput = throughput;
        }
    }
}