package com.codesync.service;

import com.codesync.model.ActivityLog;
import com.codesync.model.Project;
import com.codesync.model.User;
import com.codesync.repository.ActivityLogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class ActivityLogService {

    private final ActivityLogRepository activityLogRepository;

    public ActivityLogService(ActivityLogRepository activityLogRepository) {
        this.activityLogRepository = activityLogRepository;
    }

    @Transactional
    public void logActivity(Project project, User user, String action, String details) {
        try {
            ActivityLog log = new ActivityLog(project, user, action, details);
            activityLogRepository.save(log);
        } catch (Exception e) {
            // Non-blocking log persistence
        }
    }

    @Transactional(readOnly = true)
    public List<ActivityLog> getRecentActivities(int limit) {
        return activityLogRepository.findTop20ByOrderByCreatedAtDesc();
    }
}
