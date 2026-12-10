package com.kosign.bizweb_lms.service.org;

import com.kosign.bizweb_lms.model.status.OrgUnitType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tree used below:
 * 1 Company
 * └─ 2 Branch
 *    ├─ 3 Department (head 30)
 *    │  └─ 4 Team (no head)
 *    └─ 5 Department (head 50)
 */
class OrgTreeRulesTest {

    private Map<Long, Long> parentOf;
    private Map<Long, OrgUnitType> typeOf;
    private Map<Long, Long> headOf;

    @BeforeEach
    void setUp() {
        parentOf = new HashMap<>();
        parentOf.put(1L, null);
        parentOf.put(2L, 1L);
        parentOf.put(3L, 2L);
        parentOf.put(4L, 3L);
        parentOf.put(5L, 2L);
        typeOf = Map.of(1L, OrgUnitType.COMPANY, 2L, OrgUnitType.BRANCH, 3L, OrgUnitType.DEPARTMENT,
                4L, OrgUnitType.TEAM, 5L, OrgUnitType.DEPARTMENT);
        headOf = new HashMap<>();
        headOf.put(2L, 20L);
        headOf.put(3L, 30L);
        headOf.put(5L, 50L);
    }

    @Test
    void movingToTopLevelIsAllowed() {
        assertNull(OrgTreeRules.whyNotMove(parentOf, typeOf, 3L, null));
    }

    @Test
    void cannotMoveUnderItself() {
        assertNotNull(OrgTreeRules.whyNotMove(parentOf, typeOf, 3L, 3L));
    }

    @Test
    void cannotMoveUnderOwnDescendant() {
        String why = OrgTreeRules.whyNotMove(parentOf, typeOf, 2L, 4L);
        assertNotNull(why);
        assertTrue(why.contains("sub-units"));
    }

    @Test
    void widerUnitCannotGoUnderNarrowerOne() {
        // Branch under a Department
        String why = OrgTreeRules.whyNotMove(parentOf, typeOf, 2L, 5L);
        assertNotNull(why);
    }

    @Test
    void sameKindMayNest() {
        // Department 5 under Department 3
        assertNull(OrgTreeRules.whyNotMove(parentOf, typeOf, 5L, 3L));
    }

    @Test
    void unknownParentIsRejected() {
        assertNotNull(OrgTreeRules.whyNotMove(parentOf, typeOf, 3L, 99L));
    }

    @Test
    void ancestorsAreNearestFirst() {
        assertEquals(List.of(3L, 2L, 1L), OrgTreeRules.ancestors(parentOf, 4L));
    }

    @Test
    void ancestorsStopOnACycle() {
        parentOf.put(1L, 4L); // broken data: 1 -> 4 -> 3 -> 2 -> 1
        assertEquals(4, OrgTreeRules.ancestors(parentOf, 4L).size());
    }

    @Test
    void subtreeContainsAllDescendants() {
        assertEquals(Set.of(2L, 3L, 4L, 5L), OrgTreeRules.subtree(parentOf, 2L));
    }

    @Test
    void teamWithoutHeadReportsToDepartmentHead() {
        assertEquals(30L, OrgTreeRules.nearestHead(parentOf, headOf, 4L, 7L));
    }

    @Test
    void headReportsToTheNextHeadUp() {
        assertEquals(20L, OrgTreeRules.nearestHead(parentOf, headOf, 3L, 30L));
    }

    @Test
    void noHeadAnywhereGivesNull() {
        assertNull(OrgTreeRules.nearestHead(parentOf, Map.of(), 4L, 7L));
    }

    @Test
    void headOfTypeFindsTheBranchHead() {
        assertEquals(20L, OrgTreeRules.nearestHeadOfType(parentOf, headOf, typeOf, 4L, OrgUnitType.BRANCH, 7L));
    }

    @Test
    void reorderPlacesUnitAtIndex() {
        assertEquals(List.of(5L, 3L), OrgTreeRules.reorder(List.of(3L, 5L), 3L, 1));
        assertEquals(List.of(9L, 3L, 5L), OrgTreeRules.reorder(List.of(3L, 5L), 9L, 0));
        assertEquals(List.of(3L, 5L, 9L), OrgTreeRules.reorder(List.of(3L, 5L), 9L, 42));
    }
}
