package com.codesync.config;

import com.codesync.model.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.mapping.event.BeforeConvertCallback;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

import java.time.LocalDateTime;

@Configuration
public class MongoEntityCallbackConfig {

    private long nextSequence(MongoOperations mongoOps, String seqName) {
        DatabaseSequence counter = mongoOps.findAndModify(
                Query.query(Criteria.where("_id").is(seqName)),
                new Update().inc("seq", 1L),
                FindAndModifyOptions.options().returnNew(true).upsert(true),
                DatabaseSequence.class
        );
        return counter != null ? counter.getSeq() : 1L;
    }

    @Bean
    public BeforeConvertCallback<Object> entityIdAndTimestampCallback(ObjectProvider<MongoOperations> mongoOpsProvider) {
        return (entity, collection) -> {
            MongoOperations mongoOps = mongoOpsProvider.getObject();
            LocalDateTime now = LocalDateTime.now();

            if (entity instanceof User u) {
                if (u.getId() == null) {
                    u.setId(nextSequence(mongoOps, "users"));
                    if (u.getCreatedAt() == null) u.setCreatedAt(now);
                }
                u.setUpdatedAt(now);
            } else if (entity instanceof Project p) {
                if (p.getId() == null) {
                    p.setId(nextSequence(mongoOps, "projects"));
                    if (p.getCreatedAt() == null) p.setCreatedAt(now);
                }
                p.setUpdatedAt(now);
            } else if (entity instanceof ProjectFile pf) {
                if (pf.getId() == null) {
                    pf.setId(nextSequence(mongoOps, "project_files"));
                    if (pf.getCreatedAt() == null) pf.setCreatedAt(now);
                }
                pf.setUpdatedAt(now);
                if (pf.getContent() != null) {
                    pf.setSizeBytes((long) pf.getContent().length());
                }
            } else if (entity instanceof ProjectMember pm) {
                if (pm.getId() == null) {
                    pm.setId(nextSequence(mongoOps, "project_members"));
                    if (pm.getJoinedAt() == null) pm.setJoinedAt(now);
                }
            } else if (entity instanceof CodingRoom cr) {
                if (cr.getId() == null) {
                    cr.setId(nextSequence(mongoOps, "coding_rooms"));
                    if (cr.getCreatedAt() == null) cr.setCreatedAt(now);
                }
                cr.setUpdatedAt(now);
            } else if (entity instanceof RoomMember rm) {
                if (rm.getId() == null) {
                    rm.setId(nextSequence(mongoOps, "room_members"));
                }
            } else if (entity instanceof ChatMessage cm) {
                if (cm.getId() == null) {
                    cm.setId(nextSequence(mongoOps, "chat_messages"));
                    if (cm.getCreatedAt() == null) cm.setCreatedAt(now);
                }
            } else if (entity instanceof FileVersion fv) {
                if (fv.getId() == null) {
                    fv.setId(nextSequence(mongoOps, "file_versions"));
                    if (fv.getCreatedAt() == null) fv.setCreatedAt(now);
                }
            } else if (entity instanceof ExecutionJob ej) {
                if (ej.getId() == null) {
                    ej.setId(nextSequence(mongoOps, "execution_jobs"));
                    if (ej.getCreatedAt() == null) ej.setCreatedAt(now);
                }
            } else if (entity instanceof ActivityLog al) {
                if (al.getId() == null) {
                    al.setId(nextSequence(mongoOps, "activity_logs"));
                    if (al.getCreatedAt() == null) al.setCreatedAt(now);
                }
            } else if (entity instanceof Notification n) {
                if (n.getId() == null) {
                    n.setId(nextSequence(mongoOps, "notifications"));
                    if (n.getCreatedAt() == null) n.setCreatedAt(now);
                }
            } else if (entity instanceof Invitation inv) {
                if (inv.getId() == null) {
                    inv.setId(nextSequence(mongoOps, "invitations"));
                    if (inv.getCreatedAt() == null) inv.setCreatedAt(now);
                }
                if (inv.getExpiresAt() == null) {
                    inv.setExpiresAt(now.plusDays(7));
                }
            } else if (entity instanceof PasswordResetOtp otp) {
                if (otp.getId() == null) {
                    otp.setId(nextSequence(mongoOps, "password_reset_otps"));
                    if (otp.getCreatedAt() == null) otp.setCreatedAt(now);
                }
            } else if (entity instanceof DirectMessage dm) {
                if (dm.getId() == null) {
                    dm.setId(nextSequence(mongoOps, "direct_messages"));
                    if (dm.getCreatedAt() == null) dm.setCreatedAt(now);
                }
            }

            return entity;
        };
    }
}
