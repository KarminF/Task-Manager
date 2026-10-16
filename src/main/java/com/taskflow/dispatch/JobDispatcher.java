package com.taskflow.dispatch;

import java.util.UUID;

public interface JobDispatcher {
    /** Returns false when dispatch is unavailable; persisted work remains eligible for redispatch. */
    boolean dispatch(UUID executionId);
}
