package vn.anlogistics.tms.shared.security;

import vn.anlogistics.tms.shared.Actor;

/** Trả lời "người này có được làm việc này không"; {@code identity} cài bằng jCasbin (ADR-18). */
public interface PermissionChecker {

    boolean isAllowed(Actor actor, Permission permission);
}
