-- Notifications copied before the log repair retain the original encoding error.
SET NAMES utf8mb4;
UPDATE notification n
JOIN agent_log l ON l.id = n.log_id
SET n.message = l.reason
WHERE l.action IN ('CREATE_PLAN', 'SAVE_REPLY', 'RELEASE', 'CREATE_ORDER', 'COMPLETE')
  AND CAST(n.message AS BINARY) <> CAST(l.reason AS BINARY)
  AND CAST(n.message AS BINARY) = CAST(
    CONVERT(CONVERT(CAST(l.reason AS BINARY) USING latin1) USING utf8mb4) AS BINARY
  );
