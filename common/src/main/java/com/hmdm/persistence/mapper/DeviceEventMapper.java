package com.hmdm.persistence.mapper;

import com.hmdm.persistence.domain.DeviceEvent;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Options;

import java.util.List;

/** MyBatis mapper for the agent lifecycle event stream ({@link DeviceEvent}). */
public interface DeviceEventMapper {

    @Insert({"INSERT INTO device_event (deviceNumber, type, ts, detail, eventId) " +
            "VALUES (#{deviceNumber}, #{type}, #{ts}, #{detail}, #{eventId}) " +
            "ON CONFLICT (deviceNumber, eventId) DO NOTHING"})
    int insert(DeviceEvent event);

    /** One multi-row INSERT, rows in list order (ids ascend with it). {@code events} must not be empty. */
    @Select(value = {"<script>INSERT INTO device_event (deviceNumber, type, ts, detail, eventId) VALUES "
            + "<foreach collection='events' item='e' separator=','>"
            + "(#{deviceNumber}, #{e.type}, #{e.ts}, #{e.detail}, #{e.eventId})</foreach> "
            + "ON CONFLICT (deviceNumber, eventId) DO NOTHING RETURNING eventId</script>"}, affectData = true)
    @Options(flushCache = Options.FlushCachePolicy.TRUE, useCache = false)
    List<String> insertAll(@Param("deviceNumber") String deviceNumber, @Param("events") List<DeviceEvent> events);

    @Select({"<script>SELECT id, deviceNumber, type, ts, detail, eventId FROM device_event " +
            "WHERE deviceNumber = #{deviceNumber} AND ts >= #{since} " +
            "<if test='beforeTs != null'>AND (ts &lt; #{beforeTs} OR (ts = #{beforeTs} AND id &lt; #{beforeId}))</if> " +
            "ORDER BY ts DESC, id DESC LIMIT #{limit}</script>"})
    List<DeviceEvent> list(@Param("deviceNumber") String deviceNumber,
                           @Param("since") long since, @Param("beforeTs") Long beforeTs,
                           @Param("beforeId") Long beforeId, @Param("limit") int limit);
}
