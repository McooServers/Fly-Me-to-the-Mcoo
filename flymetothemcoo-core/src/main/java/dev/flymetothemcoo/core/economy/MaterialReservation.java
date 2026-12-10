package dev.flymetothemcoo.core.economy;

import dev.flymetothemcoo.core.MaterialRequirement;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Pure-Java all-or-nothing material reservation planner for craft/repair requirements.
 *
 * <p>The plan is a maximum-flow assignment between requirements and inventory slots, so one slot
 * can never be counted twice across overlapping exact-item and {@code #tag} requirements. The
 * adapter applies {@link Plan#deductPerSlot()} only when {@link Plan#allSatisfied()} is true, which
 * keeps deduction atomic with zero partial loss.</p>
 *
 * <p>{@code deductPerSlot[i]} is aligned with the input {@code slots} list (not the inventory slot
 * number); use {@link Slot#index()} to map back to the real inventory slot.</p>
 */
public final class MaterialReservation {
    private MaterialReservation() {
    }

    /** One inventory stack snapshot. {@code matchingTags} holds requirement tag strings such as
     * {@code #minecraft:planks} that this stack satisfies. */
    public record Slot(int index, String itemId, int count, Set<String> matchingTags) {
        public Slot {
            if (index < 0) {
                throw new IllegalArgumentException("slot index must be >= 0");
            }
            if (itemId == null || itemId.isBlank()) {
                throw new IllegalArgumentException("slot itemId must not be blank");
            }
            if (count < 0) {
                throw new IllegalArgumentException("slot count must be >= 0");
            }
            itemId = itemId.trim();
            matchingTags = matchingTags == null ? Set.of()
                    : Collections.unmodifiableSet(new LinkedHashSet<>(matchingTags));
        }

        public boolean matches(MaterialRequirement requirement) {
            return requirement.isTag()
                    ? matchingTags.contains(requirement.item())
                    : itemId.equals(requirement.item());
        }
    }

    /** Per-requirement preview values in the same order as the input requirement list. */
    public record RequirementAvailability(String itemOrTag, int required, int available) {
    }

    /**
     * Reservation result. Arrays are aligned with the planner inputs and defensively copied.
     */
    public record Plan(List<RequirementAvailability> requirements, boolean allSatisfied,
                       int[] deductPerSlot, int[] deductPerRequirement) {
        public Plan {
            requirements = requirements == null ? List.of() : List.copyOf(requirements);
            deductPerSlot = deductPerSlot == null ? new int[0] : deductPerSlot.clone();
            deductPerRequirement = deductPerRequirement == null ? new int[0]
                    : deductPerRequirement.clone();
        }

        @Override
        public int[] deductPerSlot() {
            return deductPerSlot.clone();
        }

        @Override
        public int[] deductPerRequirement() {
            return deductPerRequirement.clone();
        }

        public int totalDeducted() {
            int total = 0;
            for (int value : deductPerSlot) {
                total += value;
            }
            return total;
        }
    }

    /**
     * Computes availability and a deduction plan.
     *
     * @param requirements craft or repair requirements; may be empty (instant craft)
     * @param slots current inventory snapshot
     * @return a feasible maximum assignment; {@code allSatisfied} is true only when every
     *         requirement is fully covered
     */
    public static Plan plan(List<MaterialRequirement> requirements, List<Slot> slots) {
        List<MaterialRequirement> reqs = requirements == null ? List.of() : requirements;
        List<Slot> stacks = slots == null ? List.of() : slots;
        int requirementCount = reqs.size();
        int slotCount = stacks.size();
        int totalRequired = 0;
        for (MaterialRequirement requirement : reqs) {
            totalRequired += requirement.count();
        }

        int source = 0;
        int requirementBase = 1;
        int slotBase = requirementBase + requirementCount;
        int sink = slotBase + slotCount;
        List<List<Edge>> graph = new ArrayList<>(sink + 1);
        for (int i = 0; i <= sink; i++) {
            graph.add(new ArrayList<>());
        }

        for (int r = 0; r < requirementCount; r++) {
            addEdge(graph, source, requirementBase + r, reqs.get(r).count());
        }
        for (int s = 0; s < slotCount; s++) {
            addEdge(graph, slotBase + s, sink, stacks.get(s).count());
        }
        List<Assignment> assignments = new ArrayList<>();
        for (int r = 0; r < requirementCount; r++) {
            MaterialRequirement requirement = reqs.get(r);
            for (int s = 0; s < slotCount; s++) {
                Slot slot = stacks.get(s);
                if (slot.count() <= 0 || !slot.matches(requirement)) {
                    continue;
                }
                int capacity = Math.min(requirement.count(), slot.count());
                Edge edge = addEdge(graph, requirementBase + r, slotBase + s, capacity);
                assignments.add(new Assignment(r, s, edge));
            }
        }

        maxFlow(graph, source, sink);

        int[] availableByRequirement = new int[requirementCount];
        int[] deductBySlot = new int[slotCount];
        int totalFlow = 0;
        for (Assignment assignment : assignments) {
            int flow = assignment.edge().initialCapacity - assignment.edge().capacity;
            if (flow <= 0) {
                continue;
            }
            availableByRequirement[assignment.requirement()] += flow;
            deductBySlot[assignment.slot()] += flow;
            totalFlow += flow;
        }

        List<RequirementAvailability> previews = new ArrayList<>(requirementCount);
        for (int r = 0; r < requirementCount; r++) {
            MaterialRequirement requirement = reqs.get(r);
            previews.add(new RequirementAvailability(requirement.item(), requirement.count(),
                    availableByRequirement[r]));
        }
        return new Plan(previews, totalFlow == totalRequired, deductBySlot,
                availableByRequirement);
    }

    private record Assignment(int requirement, int slot, Edge edge) {
    }

    private static final class Edge {
        private final int to;
        private final int reverseIndex;
        private final int initialCapacity;
        private int capacity;

        private Edge(int to, int reverseIndex, int capacity) {
            this.to = to;
            this.reverseIndex = reverseIndex;
            this.initialCapacity = capacity;
            this.capacity = capacity;
        }
    }

    private static Edge addEdge(List<List<Edge>> graph, int from, int to, int capacity) {
        Edge forward = new Edge(to, graph.get(to).size(), capacity);
        Edge reverse = new Edge(from, graph.get(from).size(), 0);
        graph.get(from).add(forward);
        graph.get(to).add(reverse);
        return forward;
    }

    private static int maxFlow(List<List<Edge>> graph, int source, int sink) {
        int total = 0;
        int[] level = new int[graph.size()];
        int[] next = new int[graph.size()];
        while (buildLevels(graph, source, sink, level)) {
            java.util.Arrays.fill(next, 0);
            int flow;
            while ((flow = sendFlow(graph, source, sink, Integer.MAX_VALUE, level, next)) > 0) {
                total += flow;
            }
        }
        return total;
    }

    private static boolean buildLevels(List<List<Edge>> graph, int source, int sink, int[] level) {
        java.util.Arrays.fill(level, -1);
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        level[source] = 0;
        queue.addLast(source);
        while (!queue.isEmpty()) {
            int node = queue.removeFirst();
            for (Edge edge : graph.get(node)) {
                if (edge.capacity > 0 && level[edge.to] < 0) {
                    level[edge.to] = level[node] + 1;
                    queue.addLast(edge.to);
                }
            }
        }
        return level[sink] >= 0;
    }

    private static int sendFlow(List<List<Edge>> graph, int node, int sink, int limit,
                                int[] level, int[] next) {
        if (node == sink) {
            return limit;
        }
        List<Edge> edges = graph.get(node);
        for (; next[node] < edges.size(); next[node]++) {
            Edge edge = edges.get(next[node]);
            if (edge.capacity <= 0 || level[edge.to] != level[node] + 1) {
                continue;
            }
            int pushed = sendFlow(graph, edge.to, sink, Math.min(limit, edge.capacity), level, next);
            if (pushed > 0) {
                edge.capacity -= pushed;
                graph.get(edge.to).get(edge.reverseIndex).capacity += pushed;
                return pushed;
            }
        }
        return 0;
    }
}