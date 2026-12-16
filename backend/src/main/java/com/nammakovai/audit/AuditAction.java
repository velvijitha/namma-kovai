package com.nammakovai.audit;

/** What an administrator did. Must match ck_audit_logs_action in the database. */
public enum AuditAction {
    CREATE, UPDATE, DELETE, ARCHIVE, RESTORE, PUBLISH, CANCEL, HIDE, UNHIDE, APPROVE, REJECT
}
