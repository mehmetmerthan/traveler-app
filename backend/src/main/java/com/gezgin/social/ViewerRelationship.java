package com.gezgin.social;

/**
 * How a viewer relates to a user (API_CONTRACT section 7, BR-12.1). The names are the values of the
 * GraphQL enum of the same name. A blocked user is not a relationship: the target does not exist for the viewer.
 */
public enum ViewerRelationship {
    /** The viewer looks at their own profile. */
    SELF,
    /** The viewer has an approved follow. */
    FOLLOWING,
    /** The viewer has a pending follow request. */
    REQUESTED,
    /** No follow and no pending request. */
    NONE
}
