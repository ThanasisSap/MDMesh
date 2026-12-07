package com.hmdm.persistence.domain;

import lombok.Getter;
import lombok.Setter;

/**
 * One row per device of a customer, joined with its last-reported applied config revision — used
 * to reconcile desired state against what each device last acknowledged.
 */
@Getter
@Setter
public class DeviceSyncRow {
    private String deviceNumber;
    private Integer configurationId;
    private String capabilitiesJson;
    private String appliedConfigRevision;
    private String telemetry;
    /** The latest config.apply result reports a deferred outcome (e.g. Wi-Fi radio Off on the only network). */
    private boolean lastApplyDeferred;
    /** Latest config.apply detail, used when a live outcome snapshot is unavailable. */
    private String lastApplyDetail;
    /** devices.wipedAt is set: the device erased itself and can't report a new revision. */
    private boolean wiped;
}
