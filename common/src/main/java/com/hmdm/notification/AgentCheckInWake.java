/* Copyright (C) 2026 the MDMesh contributors. Licensed under the Apache License, Version 2.0. */
package com.hmdm.notification;

/** Signal-only bridge for plugins; actual operations are fetched through authenticated device APIs. */
public interface AgentCheckInWake {
    void wake(String deviceNumber);
}
