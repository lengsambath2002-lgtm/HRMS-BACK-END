package com.kosign.bizweb_lms.service.org;

import com.kosign.bizweb_lms.model.status.OrgUnitType;

import java.util.*;

/**
 * Rules of a company's unit tree, free of the database so they can be unit tested.
 * The tree is given as maps: unit id -> parent id (null for a top unit), unit id -> type,
 * unit id -> head user id.
 */
public final class OrgTreeRules {

    private OrgTreeRules() {
    }

    /**
     * Checks that {@code unitId} may be placed under {@code newParentId} (null = top level).
     *
     * @return null when allowed, otherwise the reason it is not
     */
    public static String whyNotMove(Map<Long, Long> parentOf, Map<Long, OrgUnitType> typeOf,
                                    long unitId, Long newParentId) {
        if (newParentId == null) return null;
        if (!typeOf.containsKey(newParentId)) return "The new parent unit does not exist.";
        if (newParentId == unitId) return "A unit cannot be placed under itself.";
        if (ancestors(parentOf, newParentId).contains(unitId)) {
            return "A unit cannot be placed under one of its own sub-units.";
        }
        OrgUnitType child = typeOf.getOrDefault(unitId, OrgUnitType.DEPARTMENT);
        OrgUnitType parent = typeOf.get(newParentId);
        if (!child.mayBeUnder(parent)) {
            return "A " + child.label() + " cannot be placed under a " + parent.label() + ".";
        }
        return null;
    }

    /** Ids of the unit's ancestors, nearest first (stops safely on a broken cycle). */
    public static List<Long> ancestors(Map<Long, Long> parentOf, Long unitId) {
        List<Long> out = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        Long p = unitId == null ? null : parentOf.get(unitId);
        while (p != null && seen.add(p)) {
            out.add(p);
            p = parentOf.get(p);
        }
        return out;
    }

    /** The unit and every unit below it. */
    public static Set<Long> subtree(Map<Long, Long> parentOf, Long unitId) {
        Map<Long, List<Long>> children = childrenOf(parentOf);
        Set<Long> out = new LinkedHashSet<>();
        Deque<Long> todo = new ArrayDeque<>();
        todo.add(unitId);
        while (!todo.isEmpty()) {
            Long u = todo.poll();
            if (out.add(u)) todo.addAll(children.getOrDefault(u, List.of()));
        }
        return out;
    }

    public static Map<Long, List<Long>> childrenOf(Map<Long, Long> parentOf) {
        Map<Long, List<Long>> children = new HashMap<>();
        parentOf.forEach((id, parent) -> {
            if (parent != null) children.computeIfAbsent(parent, k -> new ArrayList<>()).add(id);
        });
        return children;
    }

    /**
     * The person an employee of {@code unitId} reports to: the head of the unit, or, when the unit
     * has no head or the employee is the head, the nearest head further up. Null when there is none.
     */
    public static Long nearestHead(Map<Long, Long> parentOf, Map<Long, Long> headOf, Long unitId, Long employeeId) {
        if (unitId == null) return null;
        List<Long> chain = new ArrayList<>();
        chain.add(unitId);
        chain.addAll(ancestors(parentOf, unitId));
        for (Long u : chain) {
            Long head = headOf.get(u);
            if (head != null && !head.equals(employeeId)) return head;
        }
        return null;
    }

    /** Head of the nearest unit of the given type at or above {@code unitId} (not the employee). */
    public static Long nearestHeadOfType(Map<Long, Long> parentOf, Map<Long, Long> headOf, Map<Long, OrgUnitType> typeOf,
                                         Long unitId, OrgUnitType type, Long employeeId) {
        if (unitId == null || type == null) return null;
        List<Long> chain = new ArrayList<>();
        chain.add(unitId);
        chain.addAll(ancestors(parentOf, unitId));
        for (Long u : chain) {
            if (typeOf.get(u) == type) {
                Long head = headOf.get(u);
                if (head != null && !head.equals(employeeId)) return head;
            }
        }
        return null;
    }

    /**
     * New sibling order after moving {@code unitId} to position {@code index} among {@code siblings}
     * (the unit itself may or may not already be in the list).
     */
    public static List<Long> reorder(List<Long> siblings, long unitId, int index) {
        List<Long> out = new ArrayList<>(siblings);
        out.remove(Long.valueOf(unitId));
        int i = Math.max(0, Math.min(index, out.size()));
        out.add(i, unitId);
        return out;
    }
}
