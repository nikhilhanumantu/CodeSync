package com.codesync.util;

import org.bson.Document;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;

/**
 * Helpers for safely reading scalar and @DocumentReference values from raw MongoDB BSON documents.
 */
public final class MongoDocUtils {

    private MongoDocUtils() {
    }

    public static Long extractRefId(Object ref) {
        if (ref instanceof Number n) {
            return n.longValue();
        }
        if (ref instanceof Document d) {
            Object id = d.get("$id");
            if (id instanceof Number n) {
                return n.longValue();
            }
        }
        return null;
    }

    public static Long toLong(Object val) {
        return val instanceof Number n ? n.longValue() : null;
    }

    public static Integer toInt(Object val, int defaultVal) {
        return val instanceof Number n ? n.intValue() : defaultVal;
    }

    public static Boolean toBoolean(Object val, boolean defaultVal) {
        return val instanceof Boolean b ? b : defaultVal;
    }

    public static LocalDateTime toLocalDateTime(Object rawDate) {
        if (rawDate instanceof LocalDateTime ldt) {
            return ldt;
        }
        if (rawDate instanceof Date d) {
            return d.toInstant().atZone(ZoneId.systemDefault()).toLocalDateTime();
        }
        if (rawDate instanceof Instant inst) {
            return inst.atZone(ZoneId.systemDefault()).toLocalDateTime();
        }
        return null;
    }
}
