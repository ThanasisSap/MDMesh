/*
 * Copyright (C) 2026 the MDMesh contributors. Licensed under the Apache License, Version 2.0.
 */
package com.hmdm.rest.json.agent;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Getter;
import lombok.Setter;

/** Optional configuration section for agents that support the DND Helper. */
@Getter
@Setter
@JsonInclude(JsonInclude.Include.NON_NULL)
public class DesiredDndProtection {
    private boolean enabled;
    private String url;
    private Integer versionCode;
    private String sha256;
}
