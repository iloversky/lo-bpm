-- 清理未注册/演示用配置 Key（仅保留系统实际读取的 Key）
DELETE FROM bpm_config_audit WHERE config_key NOT IN (
  'auth.rateLimitPerMinute',
  'notify.todo.channels', 'notify.todo.processUrl', 'notify.retry.max', 'notify.retry.intervalSeconds',
  'timeout.policy.dueHours', 'timeout.policy.remindEnabled', 'timeout.policy.remindMaxCount',
  'timeout.policy.remindIntervalMinutes', 'timeout.policy.escalateEnabled', 'timeout.policy.escalationExpression',
  'timeout.policy.autoPassEnabled', 'timeout.leaderApiUrl', 'timeout.holiday.source', 'timeout.holiday.apiUrl',
  'todo.unified.enabled', 'todo.unified.pushUrl', 'todo.unified.completeUrl', 'todo.unified.authType',
  'todo.unified.authToken', 'todo.unified.timeoutMs', 'todo.unified.maxRetry',
  'agent.external.enabled', 'agent.external.endpoint', 'agent.external.authType', 'agent.external.authToken',
  'agent.external.timeoutMs', 'agent.external.cacheTtlSeconds', 'agent.external.fallback'
);

DELETE FROM bpm_config_item WHERE config_key NOT IN (
  'auth.rateLimitPerMinute',
  'notify.todo.channels', 'notify.todo.processUrl', 'notify.retry.max', 'notify.retry.intervalSeconds',
  'timeout.policy.dueHours', 'timeout.policy.remindEnabled', 'timeout.policy.remindMaxCount',
  'timeout.policy.remindIntervalMinutes', 'timeout.policy.escalateEnabled', 'timeout.policy.escalationExpression',
  'timeout.policy.autoPassEnabled', 'timeout.leaderApiUrl', 'timeout.holiday.source', 'timeout.holiday.apiUrl',
  'todo.unified.enabled', 'todo.unified.pushUrl', 'todo.unified.completeUrl', 'todo.unified.authType',
  'todo.unified.authToken', 'todo.unified.timeoutMs', 'todo.unified.maxRetry',
  'agent.external.enabled', 'agent.external.endpoint', 'agent.external.authType', 'agent.external.authToken',
  'agent.external.timeoutMs', 'agent.external.cacheTtlSeconds', 'agent.external.fallback'
);