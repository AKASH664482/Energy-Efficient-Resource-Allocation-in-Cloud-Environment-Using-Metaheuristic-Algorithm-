package simulation.fitness;

import java.util.List;

import org.cloudbus.cloudsim.Cloudlet;
import org.cloudbus.cloudsim.Vm;

import simulation.metrics.MetricsCalculator;

public class FitnessCalculator {
    private MetricsCalculator metrics = new MetricsCalculator();

    // weights for composite fitness (tune to your needs)
    private double wMakespan = 0.35;
    private double wResponse = 0.25;
    private double wCost = 0.15;
    private double wEnergy = 0.15;
    private double wThroughput = 0.10; // note: throughput is inversely related so we'll subtract it

    // parameters for energy/cost estimation (set by caller or keep defaults)
    private double costPerSecond = 0.05; // example datacenter cost ($/s)
    private double idlePower = 100.0; // watts
    private double maxPower = 200.0;  // watts

    public FitnessCalculator() {}

    public FitnessCalculator(double costPerSecond, double idlePower, double maxPower) {
        this.costPerSecond = costPerSecond;
        this.idlePower = idlePower;
        this.maxPower = maxPower;
    }

    /**
     * Compute scalar fitness from finished cloudlets & vm list.
     * Lower fitness == better.
     */
    public double compute(List<Cloudlet> finishedCloudlets, List<Vm> vmList) {
        double makespan = metrics.makespan(finishedCloudlets);
        double response = metrics.responseTime(finishedCloudlets);
        double cost = metrics.cost(finishedCloudlets, costPerSecond);
        double energy = metrics.energy(vmList, finishedCloudlets, idlePower, maxPower);
        double throughput = metrics.throughput(finishedCloudlets);

        // Normalize values to avoid domination (simple normalization by small constants).
        // For production you should normalise by observed ranges or use z-scores.
        double normMakespan = makespan;       // keep as-is or divide by expected scale
        double normResponse = response;
        double normCost = cost;
        double normEnergy = energy / 1000.0;  // scale down Joules to kJ to reduce magnitude
        double normThroughput = throughput;   // higher is better

        // We build a score where lower is better: combine costs and subtract throughput contribution.
        double score = 0.0;
        score += wMakespan * normMakespan;
        score += wResponse * normResponse;
        score += wCost * normCost;
        score += wEnergy * normEnergy;
        // throughput reduces score (higher throughput improves fitness)
        score -= wThroughput * normThroughput;

        return score;
    }

    // setters so you can change weighting/params from SimulationRunner
    public void setWeights(double wMakespan, double wResponse, double wCost, double wEnergy, double wThroughput) {
        this.wMakespan = wMakespan;
        this.wResponse = wResponse;
        this.wCost = wCost;
        this.wEnergy = wEnergy;
        this.wThroughput = wThroughput;
    }

    public void setCostPerSecond(double costPerSecond) { this.costPerSecond = costPerSecond; }
    public void setPowerModel(double idlePower, double maxPower) { this.idlePower = idlePower; this.maxPower = maxPower; }
}