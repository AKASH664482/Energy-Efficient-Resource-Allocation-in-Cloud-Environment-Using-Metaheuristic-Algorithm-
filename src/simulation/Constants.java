package simulation;

public class Constants {

    // --- SIMULATION PARAMETERS ---
    public static final int NUM_CLOUDLET_S = 100;
    public static final int NUM_VMS = 20;
    public static final int NUM_HOSTS = 2; // We need at least 1 host

    // --- HOST PARAMETERS ---
    public static final int HOST_MIPS = 10000; // Million Instructions Per Second
    public static final int HOST_RAM = 8192; // 8GB
    public static final long HOST_BW = 100000; // 100 Mbps
    public static final long HOST_STORAGE = 1000000; // 1TB

    // --- VM PARAMETERS ---
    public static final int VM_MIPS = 1000;
    public static final int VM_RAM = 512; // 512MB
    public static final long VM_BW = 1000; // 1 Mbps
    public static final long VM_SIZE = 10000; // 10GB
    public static final int VM_PES = 1; // Number of CPUs
    public static final String VM_VMM = "Xen";
    public static final double VM_COST_PER_SEC = 0.12; // Cost in $ per second
    public static final double VM_COST_PER_MEM = 0.05; // Cost in $ per MB
    public static final double VM_COST_PER_STORAGE = 0.01; // Cost in $ per MB
    public static final double VM_COST_PER_BW = 0.1; // Cost in $ per Mbps

    // --- CLOUDLET (TASK) PARAMETERS ---
    public static final long CLOUDLET_LENGTH_MIN = 500;
    public static final long CLOUDLET_LENGTH_MAX = 5000;
    public static final long CLOUDLET_FILE_SIZE = 300;
    public static final long CLOUDLET_OUTPUT_SIZE = 300;

    // --- ALGORITHM PARAMETERS ---
    public static final int POPULATION_SIZE = 50;
    public static final int MAX_ITERATIONS = 100;

    // --- RHO PARAMETERS ---
    public static final double HERDING_PROBABILITY = 0.7; // 70% chance to follow leader
    public static final double GRAZING_PROBABILITY = 0.1; // 10% chance to mutate (explore)

    // --- PSO PARAMETERS (for RHOPSO) ---
    public static final double INERTIA_WEIGHT = 0.729;
    public static final double C1_COGNITIVE = 1.49445; // pBest
    public static final double C2_SOCIAL = 1.49445; // gBest

}