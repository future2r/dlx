package name.ulbricht.dlx.simulator;

import static java.util.Objects.requireNonNull;

/// Listener notified at the start and end of every simulation cycle.
///
/// [CycleState#START] is sent **before** any pipeline stage executes, so it is
/// the correct time to clear per-cycle highlights or other transient display
/// state. [CycleState#END] is sent **after** all latches have been committed and
/// carries the post-cycle snapshot — use it to update pipeline, cycle-counter,
/// and PC displays. It is also sent when a program has been loaded.
@FunctionalInterface
public interface CycleListener {

    /// The state of the cycle
    enum CycleState {

        /// The cycle is starting, before any pipeline stage executes.
        START,

        /// The cycle is ending, after all latches have been committed.
        END
    }

    /// Immutable snapshot of the CPU at the start or end of a cycle, delivered to
    /// [#onCycle].
    ///
    /// @param state          the state of the cycle
    /// @param cycles         the number of completed cycles
    /// @param programCounter the program counter
    /// @param halted         whether the CPU is halted
    /// @param pipeline       immutable snapshot of all four pipeline latches
    record Cycle(CycleState state, long cycles, int programCounter, boolean halted,
            CPU.PipelineSnapshot pipeline) {

        /// Creates a new record and validates the components.
        public Cycle {
            requireNonNull(state);
            requireNonNull(pipeline, "pipeline must not be null");
        }
    }

    /// Called at the start and at the end of a cycle.
    ///
    /// @param cycle the snapshot of the cycle
    void onCycle(Cycle cycle);
}
