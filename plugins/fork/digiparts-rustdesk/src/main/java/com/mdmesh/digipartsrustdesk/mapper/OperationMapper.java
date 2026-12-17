/* Copyright (C) 2026 the MDMesh contributors. Licensed under the Apache License, Version 2.0. */
package com.mdmesh.digipartsrustdesk.mapper;

import com.mdmesh.digipartsrustdesk.domain.Operation;
import org.apache.ibatis.annotations.*;
import java.util.List;

public interface OperationMapper {
    @Insert("INSERT INTO plugin_digiparts_rustdesk_operations (deviceId,kind,action,revision,ciphertext,state,attempts,lease,nextAt,expiresAt,updatedAt) " +
            "VALUES (#{deviceId},#{kind},#{action},#{revision},#{ciphertext},#{state},#{attempts},#{lease},#{nextAt},#{expiresAt},#{updatedAt}) " +
            "ON CONFLICT (deviceId,kind) DO UPDATE SET action=EXCLUDED.action,revision=EXCLUDED.revision,ciphertext=EXCLUDED.ciphertext,state=EXCLUDED.state," +
            "attempts=EXCLUDED.attempts,lease=EXCLUDED.lease,nextAt=EXCLUDED.nextAt,expiresAt=EXCLUDED.expiresAt,updatedAt=EXCLUDED.updatedAt")
    void save(Operation op);

    @Select("SELECT * FROM plugin_digiparts_rustdesk_operations WHERE deviceId=#{id} ORDER BY kind FOR UPDATE")
    List<Operation> lock(@Param("id") int id);

    @Select("SELECT kind, action, state, attempts, updatedAt, expiresAt FROM plugin_digiparts_rustdesk_operations WHERE deviceId=#{id} ORDER BY kind")
    List<Operation> status(@Param("id") int id);

    /** Fleet view reads only non-secret operation metadata. */
    @Select("SELECT deviceId, kind, action, state, attempts, updatedAt, expiresAt FROM plugin_digiparts_rustdesk_operations WHERE kind='password'")
    List<Operation> allPasswordStatuses();

    // Serialize replacement, delivery and acknowledgement even before the first operation row exists.
    @Select("SELECT id FROM devices WHERE id=#{id} FOR UPDATE")
    Integer lockDevice(@Param("id") int id);
}
