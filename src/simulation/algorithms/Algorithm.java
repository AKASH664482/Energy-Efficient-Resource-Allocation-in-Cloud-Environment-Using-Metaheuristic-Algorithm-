package simulation.algorithms;


import java.util.List;
import org.cloudbus.cloudsim.Cloudlet;
import org.cloudbus.cloudsim.Vm;


public interface Algorithm {
    /**
     * Run the algorithm and return a mapping: cloudletIndex -> vmIndex
     */
    int[] run(List<Cloudlet> cloudletList, List<Vm> vmList);


    /** readable name for experiments */
    String getName();
}