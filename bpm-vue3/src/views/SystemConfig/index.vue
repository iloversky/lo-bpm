<template>
  <div class="system-config-page">
    <n-card :title="sectionTitle" :bordered="false">
      <div v-if="feedback" class="feedback">{{ feedback }}</div>

      <!-- 系统注册 -->
      <template v-if="props.tab === 'system-categories'">
        <n-space vertical>
          <div class="toolbar">
            <n-button type="primary" @click="openCategoryDrawer()">注册系统</n-button>
            <n-button @click="loadCategories">刷新列表</n-button>
          </div>
          <div v-if="categories.length === 0" class="empty">暂无系统注册，点击“注册系统”新增。</div>
          <template v-else>
            <div class="table-scroll"><table class="data-table">
              <thead>
                <tr><th>系统 ID</th><th>系统编码</th><th>系统名称</th><th>状态</th><th>操作</th></tr>
              </thead>
              <tbody>
                <tr v-for="c in categoriesPager.items" :key="String(c.id)">
                  <td>{{ c.id }}</td>
                  <td class="mono">{{ c.sysCode }}</td>
                  <td>{{ c.sysName }}</td>
                  <td>{{ c.enabled ? '启用' : '停用' }}</td>
                  <td>
                    <n-space size="small">
                      <n-button size="tiny" @click="openCategoryDrawer(c)">编辑</n-button>
                      <n-button size="tiny" @click="onDeleteCategory(c)">删除</n-button>
                    </n-space>
                  </td>
                </tr>
              </tbody>
            </table></div>
            <div class="pager">
              <n-pagination
                v-model:page="categoriesPager.page"
                v-model:page-size="categoriesPager.pageSize"
                :item-count="categoriesPager.total"
                :page-sizes="[10, 20, 50]"
                show-size-picker
              />
            </div>
          </template>
        </n-space>
      </template>

      <!-- 系统接入 -->
      <template v-if="props.tab === 'systems'">
        <n-space vertical>
          <div class="toolbar">
            <n-button type="primary" @click="openSystemDrawer()">接入系统</n-button>
            <n-button @click="loadSystems">刷新列表</n-button>
          </div>
          <n-alert v-if="oneTimeSecret" type="warning" title="一次性凭证（仅展示一次，请立即保存）">
            <div v-if="oneTimeSecret.appKey" class="mono">appKey: {{ oneTimeSecret.appKey }}</div>
            <div v-if="oneTimeSecret.appSecret" class="mono">appSecret: {{ oneTimeSecret.appSecret }}</div>
            <div v-if="oneTimeSecret.token" class="mono">token: {{ oneTimeSecret.token }}</div>
          </n-alert>
          <div class="hint">系统编码与名称来自“系统注册”；接入后可为该系统配置访问凭证、Token 与流程授权。</div>
          <div v-if="systems.length === 0" class="empty">暂无系统接入，点击“接入系统”配置访问凭证。</div>
          <template v-else>
            <div class="table-scroll"><table class="data-table">
              <thead>
                <tr><th>编码</th><th>名称</th><th>授权范围</th><th>状态</th><th>AppKey</th><th>Scopes</th><th>默认 Access TTL（分钟）</th><th>IP 白名单</th><th>操作</th></tr>
              </thead>
              <tbody>
                <tr v-for="s in systemsPager.items" :key="String(s.systemCode)">
                  <td>{{ s.systemCode }}</td>
                  <td>{{ s.systemName }}</td>
                  <td>{{ formatGrantSummary(s) }}</td>
                  <td>{{ s.status }}</td>
                  <td class="mono">{{ s.appKey }}</td>
                  <td>{{ s.allowedScopes }}</td>
                  <td>{{ s.tokenTtlMinutes }}</td>
                  <td>{{ s.ipWhitelist || '-' }}</td>
                  <td>
                    <n-space size="small">
                      <n-button size="tiny" @click="openSystemDrawer(s)">编辑</n-button>
                      <n-button size="tiny" @click="onRotateSecret(String(s.systemCode))">轮换密钥</n-button>
                      <n-button size="tiny" @click="openTokenDrawer(String(s.systemCode))">Token</n-button>
                      <n-button size="tiny" @click="openExampleDrawer(s)">接入示例</n-button>
                    </n-space>
                  </td>
                </tr>
              </tbody>
            </table></div>
            <div class="pager">
              <n-pagination
                v-model:page="systemsPager.page"
                v-model:page-size="systemsPager.pageSize"
                :item-count="systemsPager.total"
                :page-sizes="[10, 20, 50]"
                show-size-picker
              />
            </div>
          </template>
        </n-space>
      </template>

      <!-- 参数配置 -->
      <template v-if="props.tab === 'config'">
        <n-space vertical>
          <div class="filter-bar filter-bar--config">
            <n-form-item class="filter-scope-item" label="作用域类型" label-placement="left">
              <n-select v-model:value="configFilter.scopeType" :options="SCOPE_TYPE_OPTIONS" placeholder="全部" clearable />
            </n-form-item>
            <n-form-item class="filter-key-item" label="配置 Key" label-placement="left">
              <n-input v-model:value="configFilter.configKey" placeholder="输入配置 Key 关键词，支持模糊查询" clearable @keyup.enter="loadConfigItems" />
            </n-form-item>
            <div class="filter-actions">
              <n-button type="primary" @click="loadConfigItems">查询</n-button>
              <n-button @click="onRefreshConfigCache">刷新缓存</n-button>
            </div>
          </div>
          <div class="toolbar">
            <n-button type="primary" :disabled="editableConfigKeyDefs.length === 0" @click="openConfigDrawer()">新增配置项</n-button>
            <n-button @click="openResolveDrawer">预览生效值</n-button>
          </div>
          <div class="hint">仅支持系统开放的非专项参数；通知策略、超时策略、待办推送、待办代理等配置请到对应专项菜单维护。</div>
          <n-card title="配置项列表" size="small">
            <div v-if="configItems.length === 0" class="empty">暂无配置项</div>
            <template v-else>
              <div class="table-scroll"><table class="data-table">
                <thead><tr><th>作用域</th><th>Key</th><th>值</th><th>类型</th><th>版本</th><th>启用</th><th>更新时间</th><th>操作</th></tr></thead>
                <tbody>
                  <tr v-for="c in configItemsPager.items" :key="String(c.id)">
                    <td>{{ c.scopeType }}:{{ c.scopeKey }}</td>
                    <td class="mono">{{ c.configKey }}</td>
                    <td class="mono">{{ c.value }}</td>
                    <td>{{ c.valueType }}{{ c.secret ? '（脱敏）' : '' }}</td>
                    <td>v{{ c.version }}</td>
                    <td>{{ c.enabled ? '启用' : '停用' }}</td>
                    <td>{{ formatTime(c.updatedAt) }}</td>
                    <td>
                      <n-space v-if="isEditableConfigItem(c)" size="small">
                        <n-button size="tiny" @click="openConfigDrawer(c)">编辑</n-button>
                        <n-button size="tiny" @click="onRollbackConfig(String(c.id))">回滚</n-button>
                        <n-button size="tiny" @click="onDeleteConfig(String(c.id))">删除</n-button>
                      </n-space>
                      <span v-else class="hint">专项菜单维护：{{ configOwnerLabel(String(c.configKey || '')) }}</span>
                    </td>
                  </tr>
                </tbody>
              </table></div>
              <div class="pager">
                <n-pagination
                  v-model:page="configItemsPager.page"
                  v-model:page-size="configItemsPager.pageSize"
                  :item-count="configItemsPager.total"
                  :page-sizes="[10, 20, 50]"
                  show-size-picker
                />
              </div>
            </template>
          </n-card>
          <n-card title="配置变更审计" size="small">
            <div v-if="configAudit.length === 0" class="empty">暂无变更记录</div>
            <template v-else>
              <div class="table-scroll"><table class="data-table data-table--no-sticky">
                <thead><tr><th>时间</th><th>动作</th><th>Key</th><th>作用域</th><th>旧值</th><th>新值</th><th>操作人</th></tr></thead>
                <tbody>
                  <tr v-for="a in configAuditPager.items" :key="String(a.id)">
                    <td>{{ formatTime(a.created_at) }}</td><td>{{ a.action }}</td><td>{{ a.config_key }}</td>
                    <td>{{ a.scope_type }}:{{ a.scope_key }}</td><td class="mono">{{ a.old_value }}</td><td class="mono">{{ a.new_value }}</td><td>{{ a.operator }}</td>
                  </tr>
                </tbody>
              </table></div>
              <div class="pager">
                <n-pagination
                  v-model:page="configAuditPager.page"
                  v-model:page-size="configAuditPager.pageSize"
                  :item-count="configAuditPager.total"
                  :page-sizes="[10, 20, 50]"
                  show-size-picker
                />
              </div>
            </template>
          </n-card>
        </n-space>
      </template>

      <!-- 消息通知 -->
      <template v-if="props.tab === 'notify'">
        <div class="notify-page">
          <div class="notify-main-tabs" role="tablist">
            <button
              v-for="item in NOTIFY_TABS"
              :key="item.value"
              type="button"
              role="tab"
              class="notify-main-tab"
              :class="{ active: notifyTab === item.value }"
              :aria-selected="notifyTab === item.value"
              @click="notifyTab = item.value"
            >
              {{ item.label }}
            </button>
          </div>

          <n-card v-if="notifyTab === 'channels'" size="small">
            <div class="notify-tab-head">
              <div class="hint">邮件与钉钉账号全局共用一套，不区分作用域；未配置时回退 application.yml / 环境变量。敏感信息加密保存，留空表示保持原值。</div>
            </div>
            <div class="notify-status-strip">
              <div><span class="summary-label">邮件通知</span><span class="status-tag" :class="{ 'is-ok': notifyChannelState.emailConfigured }">{{ notifyChannelState.emailConfigured ? '已配置' : '未配置' }}</span></div>
              <div><span class="summary-label">钉钉群机器人</span><span class="status-tag" :class="{ 'is-ok': notifyChannelState.dingtalkConfigured }">{{ notifyChannelState.dingtalkConfigured ? '已配置' : '未配置' }}</span></div>
            </div>
            <div class="channel-grid">
              <div class="channel-section">
                <div class="channel-title">
                  <span>邮件通知（SMTP）</span>
                  <span class="status-tag" :class="{ 'is-ok': notifyChannelState.emailConfigured }">{{ notifyChannelState.emailConfigured ? '已配置' : '未配置' }}</span>
                </div>
                <div class="channel-form-grid">
                  <div class="channel-field">
                    <span class="channel-label">SMTP 主机</span>
                    <n-input v-model:value="notifyChannelForm.emailHost" placeholder="smtp.example.com" />
                  </div>
                  <div class="channel-field">
                    <span class="channel-label">SMTP 端口</span>
                    <n-input v-model:value="notifyChannelForm.emailPort" placeholder="587" />
                  </div>
                  <div class="channel-field">
                    <span class="channel-label">用户名</span>
                    <n-input v-model:value="notifyChannelForm.emailUsername" placeholder="可选" />
                  </div>
                  <div class="channel-field">
                    <span class="channel-label">密码 / 授权码</span>
                    <n-input
                      v-model:value="notifyChannelForm.emailPassword"
                      type="password"
                      :placeholder="notifyChannelState.emailPasswordConfigured ? '已配置，留空保持不变' : '请输入密码或授权码'"
                    />
                  </div>
                  <div class="channel-field channel-field--full">
                    <span class="channel-label">发件人邮箱</span>
                    <n-input v-model:value="notifyChannelForm.emailFrom" placeholder="noreply@example.com" />
                  </div>
                </div>
                <div class="channel-switch-row">
                  <div class="channel-switch">
                    <span class="channel-label">SSL</span>
                    <n-radio-group v-model:value="notifyChannelForm.emailSslEnabled">
                      <n-radio-button :value="true">启用</n-radio-button>
                      <n-radio-button :value="false">停用</n-radio-button>
                    </n-radio-group>
                  </div>
                  <div class="channel-switch">
                    <span class="channel-label">STARTTLS</span>
                    <n-radio-group v-model:value="notifyChannelForm.emailStarttlsEnabled">
                      <n-radio-button :value="true">启用</n-radio-button>
                      <n-radio-button :value="false">停用</n-radio-button>
                    </n-radio-group>
                  </div>
                </div>
                <div class="hint">465 端口通常启用 SSL；587 端口通常启用 STARTTLS。二者只能启用一个。</div>
                <div class="channel-actions">
                  <n-button size="small" @click="openNotifyTest('EMAIL')">发送测试邮件</n-button>
                </div>
              </div>

              <div class="channel-section">
                <div class="channel-title">
                  <span>钉钉群机器人</span>
                  <span class="status-tag" :class="{ 'is-ok': notifyChannelState.dingtalkConfigured }">{{ notifyChannelState.dingtalkConfigured ? '已配置' : '未配置' }}</span>
                </div>
                <div class="channel-field">
                  <span class="channel-label">Webhook 地址</span>
                  <n-input v-model:value="notifyChannelForm.dingtalkWebhook" placeholder="https://oapi.dingtalk.com/robot/send?access_token=..." />
                </div>
                <div class="channel-field">
                  <span class="channel-label">加签密钥（可选）</span>
                  <n-input
                    v-model:value="notifyChannelForm.dingtalkSecret"
                    type="password"
                    :placeholder="notifyChannelState.dingtalkSecretConfigured ? '已配置，留空保持不变' : '填写机器人安全设置的加签密钥'"
                  />
                </div>
                <div class="hint">钉钉通知统一发送到该全局群机器人；加签密钥留空表示不启用加签。</div>
                <div class="channel-actions">
                  <n-button size="small" @click="openNotifyTest('DINGTALK')">发送测试消息</n-button>
                </div>
              </div>
            </div>
            <div class="toolbar">
              <n-button type="primary" @click="onSaveNotifyChannelSettings">保存渠道配置</n-button>
              <n-button @click="loadNotifyChannelSettings">重新加载</n-button>
            </div>
          </n-card>

          <n-card v-else-if="notifyTab === 'templates'" size="small">
            <div class="notify-tab-head">
              <div class="hint">固定四类模板类型，按“系统 + 模板类型 + 渠道”匹配；待办通知与超时通知共用一套模板。</div>
            </div>
            <div class="filter-bar filter-bar--config">
              <n-form-item label="业务系统">
                <n-select v-model:value="notifyTemplateFilter.systemCode" :options="notifyTemplateSystemOptions" clearable placeholder="全部系统" />
              </n-form-item>
              <n-form-item label="模板类型">
                <n-select v-model:value="notifyTemplateFilter.templateCode" :options="notifyTemplateTypeFilterOptions" clearable placeholder="全部类型" />
              </n-form-item>
              <n-form-item label="渠道">
                <n-select v-model:value="notifyTemplateFilter.channel" :options="CHANNEL_OPTIONS" clearable placeholder="全部渠道" />
              </n-form-item>
              <div class="filter-actions">
                <n-button @click="onResetNotifyTemplateFilter">重置</n-button>
                <n-button @click="onQueryNotifyTemplates">查询</n-button>
                <n-button type="primary" @click="openTemplateDrawer()">新增通知模板</n-button>
              </div>
            </div>
            <div v-if="filteredNotifyTemplates.length === 0" class="empty">暂无符合条件的通知模板</div>
            <template v-else>
              <div class="table-scroll"><table class="data-table">
                <thead><tr><th>系统</th><th>模板类型</th><th>名称</th><th>渠道</th><th>标题 / 内容摘要</th><th>启用</th><th>操作</th></tr></thead>
                <tbody>
                  <tr v-for="t in notifyTemplatesPager.items" :key="String(t.id)">
                    <td>{{ t.system_code }}</td>
                    <td>{{ notifyTemplateTypeLabel(String(t.template_code)) }}<div class="hint mono">{{ t.template_code }}</div></td>
                    <td>{{ t.name }}</td>
                    <td><span class="status-tag is-neutral">{{ t.channel }}</span></td>
                    <td>
                      <div class="cell-main">{{ t.title_template || '-' }}</div>
                      <div class="cell-sub">{{ t.content_template || '-' }}</div>
                    </td>
                    <td><span class="status-tag" :class="{ 'is-ok': t.enabled }">{{ t.enabled ? '启用' : '停用' }}</span></td>
                    <td><n-button size="tiny" @click="openTemplateDrawer(t)">编辑</n-button></td>
                  </tr>
                </tbody>
              </table></div>
              <div class="pager">
                <n-pagination
                  v-model:page="notifyTemplatesPager.page"
                  v-model:page-size="notifyTemplatesPager.pageSize"
                  :item-count="notifyTemplatesPager.total"
                  :page-sizes="[10, 20, 50]"
                  show-size-picker
                />
              </div>
            </template>
          </n-card>

          <n-card v-else-if="notifyTab === 'policies'" size="small">
            <div class="notify-tab-head">
              <div class="hint">待办与超时通知共用同一套策略；优先级：流程策略 &gt; 系统策略 &gt; 全局默认；同一字段自上而下逐级覆盖，未配置字段自动继承上层，不细分到节点。</div>
              <div class="notify-tab-actions">
                <n-button @click="openNotifyPreviewDrawer">生效预览</n-button>
              </div>
            </div>
            <div class="toolbar">
              <n-button type="primary" @click="openNotifyPolicyDrawer()">新增策略</n-button>
              <n-button @click="loadNotifyPolicies">刷新策略列表</n-button>
            </div>
            <div v-if="notifyPolicies.length === 0" class="empty">暂无通知策略</div>
            <template v-else>
              <div class="table-scroll"><table class="data-table">
                <thead><tr><th>策略作用域</th><th>作用域键</th><th>通知渠道</th><th>处理地址</th><th>失败重试</th><th>重试间隔（秒）</th><th>最近更新</th><th>操作</th></tr></thead>
                <tbody>
                  <tr v-for="p in notifyPoliciesPager.items" :key="`${p.scopeType}:${p.scopeKey}`">
                    <td>
                      <span class="status-tag" :class="policyScopeClass(p.scopeType)">{{ policyScopeLabel(String(p.scopeType || '')) }}</span>
                    </td>
                    <td class="mono">{{ p.scopeKey }}</td>
                    <td>
                      <span v-if="Array.isArray(p.channels) && p.channels.length" class="channel-tags">
                        <span v-for="ch in p.channels" :key="String(ch)" class="status-tag is-neutral">{{ ch }}</span>
                      </span>
                      <span v-else>-</span>
                    </td>
                    <td class="mono">{{ p.processUrl || '-' }}</td>
                    <td>{{ p.retryMax ?? '-' }} 次</td>
                    <td>{{ p.retryIntervalSeconds ?? '-' }}</td>
                    <td>{{ formatTime(p.updatedAt) }}<span v-if="p.updatedBy"> / {{ p.updatedBy }}</span></td>
                    <td>
                      <n-space size="small">
                        <n-button size="tiny" @click="openNotifyPolicyDrawer(p)">编辑</n-button>
                        <n-button size="tiny" @click="onDeleteNotifyPolicy(p)">删除</n-button>
                      </n-space>
                    </td>
                  </tr>
                </tbody>
              </table></div>
              <div class="pager">
                <n-pagination
                  v-model:page="notifyPoliciesPager.page"
                  v-model:page-size="notifyPoliciesPager.pageSize"
                  :item-count="notifyPoliciesPager.total"
                  :page-sizes="[10, 20, 50]"
                  show-size-picker
                />
              </div>
            </template>
          </n-card>

          <n-card v-else size="small">
            <div class="notify-tab-head">
              <div class="hint">记录测试发送与业务通知的发送结果；失败记录可重试，失败原因会保留在日志中。</div>
              <div class="notify-tab-actions">
                <n-button @click="openNotifyTestDrawer">测试发送</n-button>
                <n-button @click="loadNotifyLogs">刷新日志</n-button>
              </div>
            </div>
            <div class="filter-bar filter-bar--config">
              <n-form-item label="业务系统">
                <n-select v-model:value="notifyLogFilter.systemCode" :options="notifyLogSystemOptions" clearable placeholder="全部系统" />
              </n-form-item>
              <n-form-item label="模板类型">
                <n-select v-model:value="notifyLogFilter.templateCode" :options="notifyTemplateTypeFilterOptions" clearable placeholder="全部类型" />
              </n-form-item>
              <n-form-item label="渠道">
                <n-select v-model:value="notifyLogFilter.channel" :options="CHANNEL_OPTIONS" clearable placeholder="全部渠道" />
              </n-form-item>
              <n-form-item label="状态">
                <n-select v-model:value="notifyLogFilter.status" :options="NOTIFY_LOG_STATUS_OPTIONS" clearable placeholder="全部状态" />
              </n-form-item>
              <div class="filter-actions">
                <n-button @click="onResetNotifyLogFilter">重置</n-button>
                <n-button @click="onQueryNotifyLogs">查询</n-button>
              </div>
            </div>
            <div v-if="filteredNotifyLogs.length === 0" class="empty">暂无符合条件的通知日志</div>
            <template v-else>
              <div class="table-scroll"><table class="data-table">
                <thead><tr><th>发送时间</th><th>业务系统</th><th>模板类型</th><th>渠道</th><th>目标</th><th>状态</th><th>错误信息</th><th>操作</th></tr></thead>
                <tbody>
                  <tr v-for="l in notifyLogsPager.items" :key="String(l.id)">
                    <td>{{ formatTime(l.created_at) }}</td>
                    <td>{{ l.system_code }}</td>
                    <td>{{ notifyTemplateTypeLabel(String(l.template_code || '')) }}<div class="hint mono">{{ l.template_code }}</div></td>
                    <td><span class="status-tag is-neutral">{{ l.channel }}</span></td>
                    <td>{{ l.target }}</td>
                    <td><span class="status-tag" :class="notifyLogStatusClass(l.status)">{{ notifyLogStatusLabel(String(l.status || '')) }}</span></td>
                    <td class="cell-error">{{ l.error_message || '-' }}</td>
                    <td>
                      <n-button v-if="String(l.status || '').toUpperCase() === 'FAILED'" size="tiny" @click="onRetryNotify(String(l.id))">重试</n-button>
                      <span v-else>-</span>
                    </td>
                  </tr>
                </tbody>
              </table></div>
              <div class="pager">
                <n-pagination
                  v-model:page="notifyLogsPager.page"
                  v-model:page-size="notifyLogsPager.pageSize"
                  :item-count="notifyLogsPager.total"
                  :page-sizes="[10, 20, 50]"
                  show-size-picker
                />
              </div>
            </template>
          </n-card>
        </div>
      </template>

      <!-- 超时配置 -->
      <template v-if="props.tab === 'timeout'">
        <n-space vertical>
          <div class="notify-main-tabs">
            <button type="button" class="notify-main-tab" :class="{ active: timeoutInnerTab === 'policy' }" @click="timeoutInnerTab = 'policy'">超时策略</button>
            <button type="button" class="notify-main-tab" :class="{ active: timeoutInnerTab === 'calendar' }" @click="timeoutInnerTab = 'calendar'">工作日历</button>
          </div>

          <!-- 超时策略列表 -->
          <template v-if="timeoutInnerTab === 'policy'">
            <div class="notify-tab-head">
              <div class="hint timeout-priority-hint">
                按 <b>节点策略 &gt; 流程策略 &gt; 业务系统策略 &gt; 全局默认</b> 逐级继承；未配置字段取上层，配置即覆盖。<br />
                到期工时按工作日历折算，首页超时统计以任务生效的到期时间为准。扫描入口 <span class="mono">POST /api/v1/timeout/scan</span> 供统一定时任务管理中心调度，本系统不内置定时任务。
              </div>
              <div class="notify-tab-actions">
                <n-button @click="openTimeoutPreview">生效预览</n-button>
                <n-button type="primary" @click="openTimeoutDrawer()">＋ 新增策略</n-button>
              </div>
            </div>

            <div class="timeout-filter-bar">
              <div class="timeout-filter-item">
                <label>策略类型</label>
                <n-select v-model:value="timeoutFilters.scopeType" :options="TIMEOUT_SCOPE_FILTER_OPTIONS" clearable placeholder="全部" @update:value="syncTimeoutFilterProcess" />
              </div>
              <div class="timeout-filter-item">
                <label>业务系统</label>
                <n-select v-model:value="timeoutFilters.systemCode" :options="registeredSystemOptions" clearable filterable placeholder="全部业务系统" @update:value="syncTimeoutFilterProcess" />
              </div>
              <div class="timeout-filter-item timeout-filter-item--wide">
                <label>流程模板</label>
                <n-select v-model:value="timeoutFilters.processKey" :options="timeoutFilterProcessOptions" clearable filterable placeholder="全部流程模板" />
              </div>
              <n-space class="timeout-filter-actions">
                <n-button @click="resetTimeoutFilters">重置</n-button>
                <n-button type="primary" @click="loadTimeoutPolicies">查询</n-button>
              </n-space>
            </div>

            <div class="table-scroll">
              <table class="data-table timeout-policy-table">
                <thead>
                  <tr>
                    <th style="width: 98px;">策略作用域</th>
                    <th>生效对象</th>
                    <th style="width: 100px;">到期工时</th>
                    <th style="width: 168px;">提醒设置</th>
                    <th style="width: 180px;">升级设置</th>
                    <th style="width: 130px;">到期自动跳过</th>
                    <th style="width: 146px;">最近更新</th>
                    <th style="width: 96px;">操作</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-if="timeoutPolicies.length === 0">
                    <td colspan="8" class="empty">暂无符合条件的超时策略</td>
                  </tr>
                  <tr v-for="p in timeoutPolicies" v-else :key="String(p.policyId)">
                    <td><span class="timeout-scope-pill" :class="timeoutScopeClass(String(p.scopeType))">{{ timeoutScopeLabel(String(p.scopeType)) }}</span></td>
                    <td>
                      <div class="cell-main">{{ timeoutObjectMain(p) }}</div>
                      <div class="cell-sub">{{ timeoutObjectSub(p) }}</div>
                    </td>
                    <td>
                      <template v-if="p.dueHours"><b>{{ p.dueHours }}</b> 工作小时</template>
                      <span v-else class="timeout-muted">继承上层</span>
                    </td>
                    <td>
                      <template v-if="p.remindEnabled">
                        <div class="cell-main">启用</div>
                        <div class="cell-sub">{{ Number(p.remindMaxCount) === 0 ? '不限次数' : '最多 ' + p.remindMaxCount + ' 次' }} · 间隔 {{ p.remindIntervalMinutes }} 分钟</div>
                      </template>
                      <span v-else class="timeout-tag off">未启用</span>
                    </td>
                    <td>
                      <template v-if="p.escalateEnabled">
                        <div class="cell-main">{{ timeoutEscalateTargetText(p) }}</div>
                        <div class="cell-sub">超时后升级一次{{ p.escalateType === 'leader' ? ' · 向上 ' + (p.escalateLevel || 1) + ' 级' : '' }}</div>
                      </template>
                      <span v-else class="timeout-tag off">未启用</span>
                    </td>
                    <td>
                      <template v-if="String(p.scopeType) === 'NODE'">
                        <span v-if="p.autoSkipEnabled" class="timeout-tag severe">启用（严重）</span>
                        <span v-else class="timeout-tag off">未启用</span>
                      </template>
                      <span v-else class="timeout-muted">仅节点可配</span>
                    </td>
                    <td class="mono">{{ formatTime(p.updatedAt) }}</td>
                    <td>
                      <n-space :wrap="false">
                        <n-button text type="primary" size="small" @click="openTimeoutDrawer(p)">编辑</n-button>
                        <n-button text type="error" size="small" @click="onDeleteTimeoutPolicy(p)">删除</n-button>
                      </n-space>
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>
            <div class="timeout-policy-footer">共 {{ timeoutPolicies.length }} 条策略</div>
          </template>

          <!-- 工作日历 -->
          <template v-else>
            <div class="hint timeout-calendar-hint">
              点击日历中的任意日期可快速标记为“节假日休息”或“调休上班”；常规工作日与上下班时段在右侧统一设置。<br />
              保存后生成新的日历版本，仅影响保存后新注册的超时任务，不回溯已在途任务。
            </div>

            <div class="cal-topbar">
              <div class="cal-identity">
                <strong>{{ calendarForm.name || '默认工作日历' }}</strong>
                <span class="timeout-tag on">启用</span>
                <span class="cal-meta">{{ calendarForm.calendarCode }} · {{ calendarForm.scope }} · v{{ calendarForm.version }}</span>
              </div>
              <n-space>
                <n-button @click="restoreCalendarDefaults">恢复默认设置</n-button>
                <n-button type="primary" @click="onSaveCalendar">保存日历</n-button>
              </n-space>
            </div>

            <div class="cal-stats">
              <div class="cal-stat"><span>每日工时</span><strong>{{ calendarDailyHours }} 小时</strong></div>
              <div class="cal-stat"><span>常规工作日</span><strong>{{ calendarForm.workdays.length }} 天 / 周</strong></div>
              <div class="cal-stat"><span>本月工作日</span><strong>{{ calendarMonthWorkdays }} 天</strong></div>
              <div class="cal-stat"><span>本月节假日 / 调休</span><strong>{{ calendarMonthHolidays }} / {{ calendarMonthMakeups }} 天</strong></div>
            </div>

            <div class="cal-layout">
              <div class="cal-panel">
                <div class="cal-panel-head">
                  <div>
                    <h3 class="cal-panel-title">日历视图</h3>
                    <div class="field-hint">点击日期后在右侧编辑当天例外，空白日为无日期。</div>
                  </div>
                  <div class="cal-month-nav">
                    <button type="button" class="cal-nav-btn" title="上个月" @click="changeCalendarMonth(-1)">‹</button>
                    <span class="cal-month-label">{{ calendarMonthLabel }}</span>
                    <button type="button" class="cal-nav-btn" title="下个月" @click="changeCalendarMonth(1)">›</button>
                  </div>
                </div>
                <div class="cal-weekdays">
                  <div v-for="w in CALENDAR_WEEKDAY_LABELS" :key="w" class="cal-weekday" :class="{ weekend: w === '六' || w === '日' }">{{ w }}</div>
                </div>
                <div class="cal-grid">
                  <template v-for="(cell, idx) in calendarCells" :key="idx">
                    <div v-if="!cell.date" class="cal-cell cal-cell--blank"></div>
                    <button
                      v-else
                      type="button"
                      class="cal-cell"
                      :class="['cal-cell--' + cell.type, { selected: selectedCalendarDate === cell.date, today: cell.date === todayDate }]"
                      @click="selectedCalendarDate = cell.date"
                    >
                      <span class="cal-day">{{ cell.day }}</span>
                      <span class="cal-tag">{{ cell.label }}</span>
                    </button>
                  </template>
                </div>
                <div class="cal-legend">
                  <span><i class="legend-dot work"></i>常规工作日</span>
                  <span><i class="legend-dot rest"></i>常规休息日</span>
                  <span><i class="legend-dot holiday"></i>节假日休息</span>
                  <span><i class="legend-dot makeup"></i>调休上班</span>
                  <span class="cal-legend-tip">蓝色边框为当前选中日期</span>
                </div>
              </div>

              <div class="cal-side">
                <div class="cal-panel">
                  <div class="cal-panel-head">
                    <h3 class="cal-panel-title">日期例外设置</h3>
                    <span class="cal-side-tip">点击左侧日期切换</span>
                  </div>
                  <template v-if="selectedCalendarDate">
                    <div class="cal-selected-date">{{ selectedCalendarDate }} · {{ selectedCalendarWeekday }}</div>
                    <div class="cal-type-options">
                      <button type="button" class="cal-type-btn" :class="{ active: selectedCalendarType === 'regular' }" @click="setCalendarDayType('regular')">跟随常规</button>
                      <button type="button" class="cal-type-btn" :class="{ active: selectedCalendarType === 'holiday' }" @click="setCalendarDayType('holiday')">节假日休息</button>
                      <button type="button" class="cal-type-btn" :class="{ active: selectedCalendarType === 'makeup' }" @click="setCalendarDayType('makeup')">调休上班</button>
                    </div>
                    <div class="field-hint">“跟随常规”按星期判断；节假日休息与调休上班会写入下方例外明细。</div>
                  </template>
                  <div v-else class="field-hint">请先在左侧日历中选择日期。</div>
                </div>

                <div class="cal-panel">
                  <div class="cal-panel-head">
                    <h3 class="cal-panel-title">常规工作时段</h3>
                    <button type="button" class="cal-inline-link" @click="restoreRegularDefaults">恢复 8 小时/日</button>
                  </div>
                  <div class="weekday-picker">
                    <button
                      v-for="item in CALENDAR_WEEKDAY_OPTIONS"
                      :key="item.value"
                      type="button"
                      class="weekday-btn"
                      :class="{ active: calendarForm.workdays.includes(item.value) }"
                      @click="toggleCalendarWorkday(item.value)"
                    >{{ item.label }}</button>
                  </div>
                  <div class="cal-time-row">
                    <label>上午</label>
                    <input type="time" class="cal-time-input" v-model="calendarForm.morningStart" />
                    <span>至</span>
                    <input type="time" class="cal-time-input" v-model="calendarForm.morningEnd" />
                  </div>
                  <div class="cal-time-row">
                    <label>下午</label>
                    <input type="time" class="cal-time-input" v-model="calendarForm.afternoonStart" />
                    <span>至</span>
                    <input type="time" class="cal-time-input" v-model="calendarForm.afternoonEnd" />
                  </div>
                  <div class="cal-time-summary">每日合计 {{ calendarDailyHours }} 工作小时</div>
                </div>

                <div class="cal-panel">
                  <div class="cal-panel-head">
                    <h3 class="cal-panel-title">节假日来源</h3>
                    <span class="timeout-tag off">全局配置</span>
                  </div>
                  <div class="cal-sync-row">
                    <n-select v-model:value="holidayForm.source" :options="HOLIDAY_SOURCE_OPTIONS" style="width: 140px" />
                    <input v-model="holidayForm.year" type="number" class="cal-year-input" placeholder="年份" min="2020" max="2100" />
                    <n-button size="small" @click="onSyncHolidays">同步节假日</n-button>
                  </div>
                  <template v-if="holidayForm.source === 'API'">
                    <input v-model="holidayForm.apiUrl" class="cal-api-input" placeholder="节假日同步接口地址 https://..." />
                  </template>
                  <div class="field-hint">{{ holidayForm.source === 'API' ? '接口同步：调用外部节假日服务并覆盖当前日历的节假日与调休日期。' : '手动维护：直接在日历中标记节假日和调休上班。' }}</div>
                </div>
              </div>
            </div>

            <div class="cal-panel cal-exception-panel">
              <div class="cal-panel-head">
                <div>
                  <h3 class="cal-panel-title">节假日与调休明细</h3>
                  <div class="field-hint">这里汇总所有日期例外，也可以直接按日期添加。</div>
                </div>
                <div class="cal-exception-toolbar">
                  <input v-model="newExceptionDate" type="date" class="cal-date-input" />
                  <n-select v-model:value="newExceptionType" :options="CALENDAR_DAY_TYPE_OPTIONS" style="width: 130px" />
                  <n-button size="small" type="primary" @click="addCalendarException">＋ 添加日期例外</n-button>
                </div>
              </div>
              <div class="table-scroll">
                <table class="data-table cal-exception-table">
                  <thead>
                    <tr><th style="width: 150px;">日期</th><th style="width: 90px;">星期</th><th style="width: 130px;">类型</th><th style="width: 90px;">操作</th></tr>
                  </thead>
                  <tbody>
                    <tr v-if="calendarExceptions.length === 0"><td colspan="4" class="empty">暂无节假日或调休日期</td></tr>
                    <tr v-for="item in calendarExceptions" v-else :key="item.date">
                      <td class="mono">{{ item.date }}</td>
                      <td>{{ dateWeekdayLabel(item.date) }}</td>
                      <td><span class="timeout-tag" :class="item.type === 'holiday' ? 'holiday' : 'makeup'">{{ item.type === 'holiday' ? '节假日休息' : '调休上班' }}</span></td>
                      <td><n-button text type="error" size="small" @click="removeCalendarException(item.date)">移除</n-button></td>
                    </tr>
                  </tbody>
                </table>
              </div>
            </div>
          </template>
        </n-space>
      </template>

      <!-- 待办推送 -->
      <template v-if="props.tab === 'todo'">
        <n-space vertical>
          <n-card title="待办推送与完成通知接口配置" size="small">
            <div class="summary-grid">
              <div><span class="summary-label">作用系统</span><span>{{ todoForm.systemCode || 'GLOBAL' }}</span></div>
              <div><span class="summary-label">启用状态</span><span>{{ todoForm.enabled ? '启用' : '停用' }}</span></div>
              <div><span class="summary-label">认证方式</span><span>{{ todoForm.authType }}</span></div>
              <div><span class="summary-label">超时时间</span><span>{{ todoForm.timeoutMs }} ms</span></div>
              <div><span class="summary-label">最大重试</span><span>{{ todoForm.maxRetry }} 次</span></div>
              <div><span class="summary-label">推送地址</span><span class="mono">{{ todoForm.pushUrl || '-' }}</span></div>
              <div><span class="summary-label">完成通知地址</span><span class="mono">{{ todoForm.completeUrl || '-' }}</span></div>
            </div>
            <div class="toolbar">
              <n-button type="primary" @click="todoDrawerOpen = true">编辑配置</n-button>
              <n-button @click="onTestPushTodo">发布测试事件并推送</n-button>
              <n-button @click="onDispatchTodo">立即分发 Outbox</n-button>
              <n-button @click="loadTodoMonitor">刷新监控</n-button>
            </div>
            <div class="hint">监控信息：{{ todoMonitor }}</div>
          </n-card>

          <n-card title="任务事件（TASK_CREATED / TASK_COMPLETED）" size="small">
            <div v-if="todoEvents.length === 0" class="empty">暂无任务事件</div>
            <template v-else>
              <div class="table-scroll"><table class="data-table">
                <thead><tr><th>ID</th><th>系统</th><th>事件</th><th>聚合 ID</th><th>状态</th><th>重试</th><th>最后错误</th><th>创建时间</th></tr></thead>
                <tbody>
                  <tr v-for="e in todoEventsPager.items" :key="String(e.id)">
                    <td class="mono">{{ e.id }}</td><td>{{ e.system_code }}</td><td>{{ e.event_type }}</td><td>{{ e.aggregate_id }}</td>
                    <td>{{ e.status }}</td><td>{{ e.retry_count }}/{{ e.max_retry }}</td><td>{{ e.last_error || '-' }}</td><td>{{ formatTime(e.created_at) }}</td>
                  </tr>
                </tbody>
              </table></div>
              <div class="pager">
                <n-pagination
                  v-model:page="todoEventsPager.page"
                  v-model:page-size="todoEventsPager.pageSize"
                  :item-count="todoEventsPager.total"
                  :page-sizes="[10, 20, 50]"
                  show-size-picker
                />
              </div>
            </template>
          </n-card>
        </n-space>
      </template>

      <!-- 人员组织接口 -->
      <template v-if="props.tab === 'identity'">
        <n-space vertical>
          <div class="toolbar">
            <n-button type="primary" @click="openIdentityDrawer()">新增接口配置</n-button>
            <n-button @click="loadIdentities">刷新列表</n-button>
          </div>
          <div class="hint">Mock Server 基础地址：{{ mockBase }}；五类接口：{{ identityCatalog.map((c) => c.interfaceCode + '（' + c.name + '）').join(' / ') }}</div>
          <div v-if="identities.length === 0" class="empty">暂无人员组织接口配置</div>
          <template v-else>
            <div class="table-scroll"><table class="data-table">
              <thead><tr><th>系统</th><th>接口</th><th>名称</th><th>URL</th><th>方法</th><th>认证</th><th>超时</th><th>版本</th><th>启用</th><th>操作</th></tr></thead>
              <tbody>
                <tr v-for="i in identitiesPager.items" :key="String(i.id)">
                  <td>{{ i.systemCode }}</td><td>{{ i.interfaceCode }}</td><td>{{ i.name || '-' }}</td>
                  <td class="mono">{{ i.baseUrl }}{{ i.path }}</td><td>{{ i.httpMethod }}</td><td>{{ i.authType }}</td>
                  <td>{{ i.readTimeoutMs }}ms</td><td>v{{ i.version }}</td><td>{{ i.enabled ? '启用' : '停用' }}</td>
                  <td>
                    <n-space size="small">
                      <n-button size="tiny" @click="openIdentityDrawer(i)">编辑</n-button>
                      <n-button size="tiny" @click="onDeleteIdentity(String(i.id))">删除</n-button>
                    </n-space>
                  </td>
                </tr>
              </tbody>
            </table></div>
            <div class="pager">
              <n-pagination
                v-model:page="identitiesPager.page"
                v-model:page-size="identitiesPager.pageSize"
                :item-count="identitiesPager.total"
                :page-sizes="[10, 20, 50]"
                show-size-picker
              />
            </div>
          </template>
        </n-space>
      </template>

      <!-- 待办代理 -->
      <template v-if="props.tab === 'agent'">
        <n-space vertical>
          <n-card title="待办任务委托处理信息外部查询配置" size="small">
            <div class="summary-grid">
              <div><span class="summary-label">作用域</span><span>{{ agentForm.scopeType }}:{{ agentForm.scopeKey }}</span></div>
              <div><span class="summary-label">启用状态</span><span>{{ agentForm.enabled ? '启用' : '停用' }}</span></div>
              <div><span class="summary-label">认证方式</span><span>{{ agentForm.authType }}</span></div>
              <div><span class="summary-label">超时时间</span><span>{{ agentForm.timeoutMs }} ms</span></div>
              <div><span class="summary-label">缓存时间</span><span>{{ agentForm.cacheTtlSeconds }} 秒</span></div>
              <div><span class="summary-label">降级策略</span><span>{{ agentForm.fallback }}</span></div>
              <div><span class="summary-label">查询地址</span><span class="mono">{{ agentForm.endpoint || '-' }}</span></div>
            </div>
            <div class="toolbar">
              <n-button type="primary" @click="agentDrawerOpen = true">编辑待办代理</n-button>
              <n-button @click="onTestAgent">测试外部接口</n-button>
              <n-button @click="onQueryAgent">查询代理人</n-button>
            </div>
            <div class="hint">BPM 仅保存接口配置与查询缓存，不保存人员主数据；外部调用失败默认降级为保持原办理人。</div>
          </n-card>

          <n-card title="代理查询审计（bpm_external_call_log · AGENT）" size="small">
            <div class="toolbar">
              <n-button @click="loadAgentAudit">刷新审计</n-button>
            </div>
            <div v-if="agentAudit.length === 0" class="empty">暂无代理查询审计记录</div>
            <template v-else>
              <div class="table-scroll"><table class="data-table">
                <thead><tr><th>时间</th><th>系统</th><th>目标</th><th>URL</th><th>结果</th><th>状态码</th><th>耗时 ms</th><th>错误</th></tr></thead>
                <tbody>
                  <tr v-for="a in agentAuditPager.items" :key="String(a.id)">
                    <td>{{ formatTime(a.created_at) }}</td><td>{{ a.system_code }}</td><td>{{ a.target }}</td><td class="mono">{{ a.url }}</td>
                    <td>{{ a.success ? '成功' : '失败' }}</td><td>{{ a.status_code || '-' }}</td><td>{{ a.duration_ms }}</td><td>{{ a.error_message || '-' }}</td>
                  </tr>
                </tbody>
              </table></div>
              <div class="pager">
                <n-pagination
                  v-model:page="agentAuditPager.page"
                  v-model:page-size="agentAuditPager.pageSize"
                  :item-count="agentAuditPager.total"
                  :page-sizes="[10, 20, 50]"
                  show-size-picker
                />
              </div>
            </template>
          </n-card>
        </n-space>
      </template>
    </n-card>

    <!-- 系统注册新增/编辑抽屉 -->
    <n-drawer v-model:show="categoryDrawerOpen" placement="right" :width="520">
      <n-drawer-content :title="editingCategoryId ? '编辑系统注册' : '注册系统'" :native-scrollbar="false">
        <n-form label-placement="top" :show-feedback="false" class="drawer-form">
          <n-form-item label="系统编码">
            <n-input v-model:value="categoryForm.sysCode" placeholder="如 ORDER、FINANCE" />
            <div class="field-hint">唯一编码，供流程归属、系统接入和各类系统级配置统一选择使用。</div>
          </n-form-item>
          <n-form-item label="系统名称">
            <n-input v-model:value="categoryForm.sysName" placeholder="如 订单中心" />
          </n-form-item>
          <n-form-item label="启用状态">
            <n-radio-group v-model:value="categoryForm.status">
              <n-radio-button value="1">启用</n-radio-button>
              <n-radio-button value="0">停用</n-radio-button>
            </n-radio-group>
            <div class="field-hint">停用后不再出现在设计器和系统接入的新增选项中，已有流程与配置不受影响。</div>
          </n-form-item>
        </n-form>
        <template #footer>
          <n-space>
            <n-button @click="categoryDrawerOpen = false">取消</n-button>
            <n-button type="primary" @click="submitCategory">{{ editingCategoryId ? '保存修改' : '注册系统' }}</n-button>
          </n-space>
        </template>
      </n-drawer-content>
    </n-drawer>

    <!-- 系统接入编辑/新增抽屉 -->
    <n-drawer v-model:show="systemDrawerOpen" placement="right" :width="560">
      <n-drawer-content :title="systemDrawerTitle" :native-scrollbar="false">
        <n-form label-placement="top" :show-feedback="false" class="drawer-form">
          <n-form-item label="系统编码">
            <n-select
              v-model:value="systemForm.systemCode"
              :options="systemFormCodeOptions"
              :disabled="!!editingSystemCode"
              filterable
              placeholder="请选择已注册系统"
              @update:value="onSystemCodeChange"
            />
            <div class="field-hint">数据来自“系统注册”；接入后编码不可修改。</div>
          </n-form-item>
          <n-form-item label="系统名称">
            <n-input v-model:value="systemForm.systemName" disabled placeholder="选择系统编码后自动带出" />
            <div class="field-hint">名称随“系统注册”自动带出，如需修改请前往“系统注册”。</div>
          </n-form-item>
          <n-form-item label="授权系统范围" required>
            <n-select
              v-model:value="systemForm.categoryIds"
              multiple
              filterable
              clearable
              :options="categorySelectOptions"
              placeholder="必选，可多选，数据来自系统注册"
              @update:value="onSystemCategoriesChange"
            />
            <div class="field-hint">必选至少一个已注册系统；未选择流程模板时，默认拥有所选系统下全部流程权限。</div>
          </n-form-item>
          <n-form-item label="授权流程模板">
            <n-select
              v-model:value="systemForm.processKeys"
              multiple
              filterable
              clearable
              :options="systemProcessOptions"
              placeholder="可选，仅展示所选授权系统下的流程模板"
            />
            <div class="field-hint">仅可选择已授权系统下的流程模板；不选模板时拥有所选系统下全部流程权限，选择后仅拥有所选模板权限。</div>
          </n-form-item>
          <n-form-item label="联系人">
            <n-input v-model:value="systemForm.contact" placeholder="系统负责人" />
          </n-form-item>
          <n-form-item label="允许的访问范围（Scopes）">
            <n-input v-model:value="systemForm.allowedScopes" placeholder="* 或 flow:read,flow:write" />
            <div class="field-hint">多个 scope 用逗号分隔；* 表示不限制。</div>
          </n-form-item>
          <n-form-item label="默认 Access Token 有效期（分钟）">
            <n-input v-model:value="systemForm.tokenTtlMinutes" placeholder="默认 60，范围 1~43200" />
            <div class="field-hint">用于 appKey/appSecret 调用 /api/v1/auth/token 换取的 ACCESS Token；手工签发 ACCESS Token 未填有效期时也使用此默认值，STATIC Token 留空默认不过期。</div>
          </n-form-item>
          <n-form-item label="IP 白名单">
            <n-input v-model:value="systemForm.ipWhitelist" placeholder="逗号分隔，支持 CIDR，如 10.0.0.0/8" />
            <div class="field-hint">留空表示不限制来源 IP。</div>
          </n-form-item>
          <n-form-item label="启用状态">
            <n-radio-group v-model:value="systemForm.status">
              <n-radio-button value="ENABLED">启用</n-radio-button>
              <n-radio-button value="DISABLED">停用</n-radio-button>
            </n-radio-group>
          </n-form-item>
        </n-form>
        <template #footer>
          <n-space>
            <n-button @click="systemDrawerOpen = false">取消</n-button>
            <n-button type="primary" @click="submitSystem">{{ editingSystemCode && editingSystemCode === systemForm.systemCode ? '保存修改' : '注册系统' }}</n-button>
          </n-space>
        </template>
      </n-drawer-content>
    </n-drawer>

    <!-- Token 管理抽屉 -->
    <n-drawer v-model:show="tokenDrawerOpen" placement="right" :width="680">
      <n-drawer-content :title="`Token 管理 - ${selectedSystem}`" :native-scrollbar="false">
        <n-form label-placement="top" :show-feedback="false" class="drawer-form">
          <n-form-item label="Token 类型">
            <n-select v-model:value="tokenForm.tokenType" :options="TOKEN_TYPE_OPTIONS" />
            <div class="field-hint">STATIC 适合长期服务间调用；ACCESS 适合有明确有效期的临时访问。</div>
          </n-form-item>
          <n-form-item label="授权范围（Scopes）">
            <n-input v-model:value="tokenForm.scopes" placeholder="留空则沿用系统允许范围" />
          </n-form-item>
          <n-form-item label="有效期（分钟）">
            <n-input v-model:value="tokenForm.ttlMinutes" placeholder="ACCESS 留空使用系统默认；STATIC 留空永不过期" />
            <div class="field-hint">填写后 ACCESS/STATIC 均按该值过期；到期后该 Token 返回 401，需重新换取或重新签发。</div>
          </n-form-item>
          <n-form-item label="流程资源授权方式">
            <n-radio-group v-model:value="tokenForm.grantMode">
              <n-radio-button value="inherit">继承凭证授权</n-radio-button>
              <n-radio-button value="custom">收窄授权范围</n-radio-button>
            </n-radio-group>
            <div class="field-hint">默认继承系统接入凭证授权；收窄时只能选择凭证已授权范围内的系统 / 流程模板。</div>
          </n-form-item>
          <template v-if="tokenForm.grantMode === 'custom'">
            <n-form-item label="Token 授权系统范围" required>
              <n-select
                v-model:value="tokenForm.categoryIds"
                multiple
                filterable
                clearable
                :options="tokenCategoryOptions"
                placeholder="必选，需在系统接入授权范围内"
                @update:value="onTokenCategoriesChange"
              />
              <div class="field-hint">仅可选择当前系统接入已授权的系统；不选模板时拥有所选系统下全部流程权限。</div>
            </n-form-item>
            <n-form-item label="Token 授权流程模板">
              <n-select
                v-model:value="tokenForm.processKeys"
                multiple
                filterable
                clearable
                :options="tokenProcessOptions"
                placeholder="可选，仅展示所选系统下的流程模板"
              />
              <div class="field-hint">仅可选择 Token 授权系统下的流程模板；不选模板时拥有所选系统下全部流程权限。</div>
            </n-form-item>
          </template>
          <n-space>
            <n-button type="primary" @click="onIssueToken">签发 Token</n-button>
          </n-space>
        </n-form>
        <div class="drawer-section-title">已签发 Token</div>
        <div v-if="tokens.length === 0" class="empty">暂无 Token</div>
        <template v-else>
          <div class="table-scroll"><table class="data-table">
            <thead><tr><th>ID</th><th>类型</th><th>前缀</th><th>Scopes</th><th>授权范围</th><th>状态</th><th>过期时间</th><th>操作</th></tr></thead>
            <tbody>
              <tr v-for="t in tokensPager.items" :key="String(t.tokenId || t.id)">
                <td class="mono">{{ t.tokenId || t.id }}</td>
                <td>{{ t.tokenType }}</td>
                <td class="mono">{{ t.tokenPrefix }}</td>
                <td>{{ t.scopes }}</td>
                <td>{{ formatTokenGrant(t) }}</td>
                <td :class="{ 'text-danger': tokenStatusLabel(t) !== String(t.status || '') }">{{ tokenStatusLabel(t) }}</td>
                <td>{{ formatTime(t.expiresAt) }}</td>
                <td>
                  <n-space size="small">
                    <n-button size="tiny" @click="onRotateToken(String(t.tokenId || t.id))">轮换</n-button>
                    <n-button size="tiny" @click="onRevokeToken(String(t.tokenId || t.id))">吊销</n-button>
                  </n-space>
                </td>
              </tr>
            </tbody>
          </table></div>
          <div class="pager">
            <n-pagination
              v-model:page="tokensPager.page"
              v-model:page-size="tokensPager.pageSize"
              :item-count="tokensPager.total"
              :page-sizes="[10, 20, 50]"
              show-size-picker
            />
          </div>
        </template>
        <template #footer>
          <n-button @click="tokenDrawerOpen = false">关闭</n-button>
        </template>
      </n-drawer-content>
    </n-drawer>

    <!-- 配置项抽屉 -->
    <n-drawer v-model:show="configDrawerOpen" placement="right" :width="560">
      <n-drawer-content title="新增 / 编辑配置项" :native-scrollbar="false">
        <n-form label-placement="top" :show-feedback="false" class="drawer-form">
          <n-form-item label="作用域类型">
            <n-select v-model:value="configForm.scopeType" :options="configScopeTypeOptions" @update:value="onConfigScopeTypeChange" />
            <div class="field-hint">决定配置生效范围：GLOBAL 全局、SYSTEM 系统；当前参数仅支持列表中的作用域。</div>
          </n-form-item>
          <n-form-item label="作用域键">
            <n-select
              v-if="configForm.scopeType === 'SYSTEM'"
              v-model:value="configForm.scopeKey"
              :options="configScopeKeyOptions"
              filterable
              placeholder="请选择已注册系统"
            />
            <n-input v-else v-model:value="configForm.scopeKey" disabled placeholder="GLOBAL" />
            <div class="field-hint">GLOBAL 作用域固定为 GLOBAL；SYSTEM 作用域从“系统注册”中选择系统编码。</div>
          </n-form-item>
          <n-form-item label="配置 Key">
            <n-select
              v-model:value="configForm.configKey"
              :options="configKeyOptions"
              :disabled="!!configEditingId"
              placeholder="请选择系统支持的配置 Key"
              @update:value="onConfigKeyChange"
            />
            <div class="field-hint">只能选择系统支持的通用参数；专项参数请在对应功能菜单维护，不允许手工录入。</div>
          </n-form-item>
          <n-form-item label="配置值">
            <n-input v-model:value="configForm.value" type="textarea" :autosize="{ minRows: 2, maxRows: 6 }" placeholder="请输入配置值" />
            <div class="field-hint">{{ currentConfigKeyDef?.description || '' }}</div>
          </n-form-item>
          <n-form-item label="值类型">
            <n-select v-model:value="configForm.valueType" :options="VALUE_TYPE_OPTIONS" disabled />
            <div class="field-hint">由配置 Key 自动决定，不可手工修改。</div>
          </n-form-item>
          <n-form-item label="说明">
            <n-input v-model:value="configForm.description" type="textarea" :autosize="{ minRows: 2, maxRows: 4 }" placeholder="说明该配置的用途和影响范围" />
          </n-form-item>
          <n-form-item label="敏感字段">
            <n-radio-group v-model:value="configForm.secret" disabled>
              <n-radio-button :value="false">否</n-radio-button>
              <n-radio-button :value="true">是</n-radio-button>
            </n-radio-group>
            <div class="field-hint">由配置 Key 自动决定；通用参数当前均不支持敏感字段。</div>
          </n-form-item>
          <n-form-item label="启用状态">
            <n-radio-group v-model:value="configForm.enabled">
              <n-radio-button :value="true">启用</n-radio-button>
              <n-radio-button :value="false">停用</n-radio-button>
            </n-radio-group>
            <div class="field-hint">停用后解析配置时不会命中该配置项。</div>
          </n-form-item>
        </n-form>
        <template #footer>
          <n-space>
            <n-button @click="configDrawerOpen = false">取消</n-button>
            <n-button type="primary" @click="onSaveConfig">保存配置</n-button>
          </n-space>
        </template>
      </n-drawer-content>
    </n-drawer>

    <!-- 配置生效值预览抽屉 -->
    <n-drawer v-model:show="resolveDrawerOpen" placement="right" :width="560">
      <n-drawer-content title="预览生效配置" :native-scrollbar="false">
        <n-form label-placement="top" :show-feedback="false" class="drawer-form">
          <n-form-item label="配置 Key">
            <n-select v-model:value="resolveForm.key" :options="allConfigKeyOptions" placeholder="请选择系统支持的配置 Key" />
          </n-form-item>
          <n-form-item label="系统编码">
            <n-select
              v-model:value="resolveForm.systemCode"
              :options="resolveSystemOptions"
              filterable
              clearable
              placeholder="可选，从系统注册中选择"
            />
          </n-form-item>
          <n-form-item label="流程 Key">
            <n-input v-model:value="resolveForm.processKey" placeholder="processKey，可选" />
          </n-form-item>
          <n-form-item label="节点 ID">
            <n-input v-model:value="resolveForm.nodeId" placeholder="nodeId，可选" />
          </n-form-item>
          <div class="field-hint">按 NODE → PROCESS → SYSTEM → GLOBAL 的优先级逐级匹配并返回生效值。</div>
        </n-form>
        <template #footer>
          <n-space>
            <n-button @click="resolveDrawerOpen = false">关闭</n-button>
            <n-button type="primary" @click="onResolveConfig">解析并预览</n-button>
          </n-space>
        </template>
      </n-drawer-content>
    </n-drawer>

    <!-- 通知模板抽屉 -->
    <n-drawer v-model:show="templateDrawerOpen" placement="right" :width="600">
      <n-drawer-content title="新增 / 编辑通知模板" :native-scrollbar="false">
        <n-form label-placement="top" :show-feedback="false" class="drawer-form">
          <n-form-item label="适用系统">
            <n-select
              v-model:value="templateForm.systemCode"
              :options="templateSystemOptions"
              filterable
              placeholder="请选择全局或已注册系统"
            />
            <div class="field-hint">数据来自“系统注册”；GLOBAL 表示全局默认模板。</div>
          </n-form-item>
          <n-form-item label="模板类型">
            <n-select
              v-model:value="templateForm.templateCode"
              :options="templateTypeOptions"
              placeholder="请选择固定模板类型"
              @update:value="onTemplateTypeChange"
            />
            <div class="field-hint">模板类型为固定枚举，后端按“模板编码 + 渠道”匹配，不再手填编码。</div>
          </n-form-item>
          <n-form-item label="模板名称">
            <n-input v-model:value="templateForm.name" placeholder="用于管理列表展示" />
          </n-form-item>
          <n-form-item label="通知渠道">
            <n-select v-model:value="templateForm.channel" :options="CHANNEL_OPTIONS" />
          </n-form-item>
          <n-form-item label="启用状态">
            <n-radio-group v-model:value="templateForm.enabled">
              <n-radio-button :value="true">启用</n-radio-button>
              <n-radio-button :value="false">停用</n-radio-button>
            </n-radio-group>
          </n-form-item>
          <n-form-item label="标题模板">
            <n-input v-model:value="templateForm.titleTemplate" placeholder="支持 ${taskName} 等变量" />
          </n-form-item>
          <n-form-item label="内容模板">
            <n-input v-model:value="templateForm.contentTemplate" type="textarea" :autosize="{ minRows: 3, maxRows: 8 }" placeholder="支持 ${taskName}/${assignee}/${processUrl}" />
            <div class="field-hint">内容模板为必填；变量使用 ${变量名} 形式。</div>
          </n-form-item>
          <n-form-item label="跳转地址模板">
            <n-input v-model:value="templateForm.actionUrlTemplate" placeholder="点击通知后的业务处理地址模板" />
          </n-form-item>
        </n-form>
        <template #footer>
          <n-space>
            <n-button @click="templateDrawerOpen = false">取消</n-button>
            <n-button type="primary" @click="onSaveTemplate">保存模板</n-button>
          </n-space>
        </template>
      </n-drawer-content>
    </n-drawer>

    <!-- 通知策略抽屉 -->
    <n-drawer v-model:show="notifyPolicyDrawerOpen" placement="right" :width="600">
      <n-drawer-content :title="notifyPolicyDrawerTitle" :native-scrollbar="false">
        <n-form label-placement="top" :show-feedback="false" class="drawer-form">
          <n-form-item label="策略类型">
            <n-select
              v-model:value="notifyPolicyForm.scopeType"
              :options="POLICY_SCOPE_TYPE_OPTIONS"
              :disabled="notifyPolicyEditing"
              placeholder="选择策略作用域"
            />
            <div class="field-hint">优先级：流程策略 &gt; 系统策略 &gt; 全局默认；编辑时不可修改作用域，如需调整请删除后重新新增。</div>
          </n-form-item>
          <n-form-item :label="notifyPolicyScopeKeyLabel">
            <n-select
              v-if="notifyPolicyForm.scopeType === 'PROCESS'"
              v-model:value="notifyPolicyForm.scopeKey"
              :options="notifyPolicyProcessOptions"
              filterable
              placeholder="选择流程"
            />
            <n-select
              v-else-if="notifyPolicyForm.scopeType === 'SYSTEM'"
              v-model:value="notifyPolicyForm.scopeKey"
              :options="notifyPolicySystemOptions"
              filterable
              placeholder="选择已注册系统"
            />
            <n-input v-else v-model:value="notifyPolicyForm.scopeKey" disabled placeholder="GLOBAL（全局默认，无需填写）" />
            <div class="field-hint">{{ notifyPolicyScopeHint }}</div>
          </n-form-item>
          <n-form-item label="通知渠道">
            <n-select v-model:value="notifyPolicyForm.channels" :options="CHANNEL_OPTIONS" multiple clearable placeholder="可多选" />
          </n-form-item>
          <n-form-item label="业务处理地址">
            <n-input v-model:value="notifyPolicyForm.processUrl" placeholder="/task/todo?taskId=${taskId}" />
            <div class="field-hint">支持 ${taskId} 变量；用于待办、超时通知模板中的 processUrl。</div>
          </n-form-item>
          <n-form-item label="失败重试次数">
            <n-input v-model:value="notifyPolicyForm.retryMax" placeholder="0~20，默认 3" />
          </n-form-item>
          <n-form-item label="重试间隔（秒）">
            <n-input v-model:value="notifyPolicyForm.retryIntervalSeconds" placeholder="1~86400，默认 60" />
          </n-form-item>
        </n-form>
        <template #footer>
          <n-space>
            <n-button @click="notifyPolicyDrawerOpen = false">取消</n-button>
            <n-button type="primary" @click="onSaveNotifyPolicy">保存策略</n-button>
          </n-space>
        </template>
      </n-drawer-content>
    </n-drawer>

    <!-- 通知策略生效预览抽屉 -->
    <n-drawer v-model:show="notifyPreviewDrawerOpen" placement="right" :width="520">
      <n-drawer-content title="生效策略预览" :native-scrollbar="false">
        <n-form label-placement="top" :show-feedback="false" class="drawer-form">
          <n-form-item label="业务系统">
            <n-select v-model:value="notifyPreviewForm.systemCode" :options="globalRegisteredSystemOptions" clearable placeholder="全局" />
          </n-form-item>
          <n-form-item label="流程策略">
            <n-select v-model:value="notifyPreviewForm.processKey" :options="notifyPreviewProcessOptions" filterable clearable placeholder="不指定流程" />
            <div class="field-hint">按 流程策略 → 系统策略 → 全局默认 逐级匹配，未配置字段自动继承上层。</div>
          </n-form-item>
        </n-form>
        <div class="drawer-section-title">当前生效值</div>
        <div class="summary-grid">
          <div><span class="summary-label">通知渠道{{ notifyScopeSource('channels') }}</span><span>{{ Array.isArray(notifyPolicy.channels) ? notifyPolicy.channels.join('、') || '-' : '-' }}</span></div>
          <div><span class="summary-label">处理地址{{ notifyScopeSource('processUrl') }}</span><span class="mono">{{ notifyPolicy.processUrl || '-' }}</span></div>
          <div><span class="summary-label">失败重试{{ notifyScopeSource('retryMax') }}</span><span>{{ notifyPolicy.retryMax ?? '-' }} 次</span></div>
          <div><span class="summary-label">重试间隔{{ notifyScopeSource('retryIntervalSeconds') }}</span><span>{{ notifyPolicy.retryIntervalSeconds ?? '-' }} 秒</span></div>
        </div>
        <template #footer>
          <n-space>
            <n-button @click="notifyPreviewDrawerOpen = false">关闭</n-button>
            <n-button type="primary" @click="loadNotifyPreview">查询生效策略</n-button>
          </n-space>
        </template>
      </n-drawer-content>
    </n-drawer>

    <!-- 通知测试发送抽屉 -->
    <n-drawer v-model:show="notifyTestDrawerOpen" placement="right" :width="520">
      <n-drawer-content title="测试发送通知" :native-scrollbar="false">
        <n-form label-placement="top" :show-feedback="false" class="drawer-form">
          <n-form-item label="系统编码">
            <n-select
              v-model:value="notifyTest.systemCode"
              :options="notifyTestSystemOptions"
              filterable
              placeholder="请选择全局或已注册系统"
            />
          </n-form-item>
          <n-form-item label="模板类型">
            <n-select v-model:value="notifyTest.templateCode" :options="NOTIFY_TEMPLATE_TYPE_OPTIONS" placeholder="请选择模板类型" />
          </n-form-item>
          <n-form-item label="通知渠道">
            <n-select v-model:value="notifyTest.channel" :options="CHANNEL_OPTIONS" />
          </n-form-item>
          <n-form-item label="接收目标">
            <n-input
              v-model:value="notifyTest.target"
              :placeholder="notifyTest.channel === 'DINGTALK' ? '可留空，默认发送到全局钉钉群' : '邮箱地址或系统用户名'"
            />
          </n-form-item>
        </n-form>
        <template #footer>
          <n-space>
            <n-button @click="notifyTestDrawerOpen = false">取消</n-button>
            <n-button type="primary" @click="onTestSend">发送测试</n-button>
          </n-space>
        </template>
      </n-drawer-content>
    </n-drawer>

    <!-- 超时策略抽屉 -->
    <n-drawer v-model:show="timeoutDrawerOpen" placement="right" :width="640">
      <n-drawer-content :title="editingTimeoutPolicy ? '编辑超时策略' : '新增超时策略'" :native-scrollbar="false">
        <n-form label-placement="top" :show-feedback="false" class="drawer-form">
          <div v-if="editingTimeoutPolicy" class="timeout-callout">编辑时策略类型与作用域对象不可修改；如需调整作用域，请新增策略后删除旧策略。</div>
          <n-form-item label="策略类型">
            <n-select
              v-model:value="timeoutPolicyForm.scopeType"
              :options="TIMEOUT_SCOPE_OPTIONS"
              :disabled="!!editingTimeoutPolicy"
              @update:value="onTimeoutScopeTypeChange"
            />
            <div class="field-hint">优先级：节点策略 &gt; 流程策略 &gt; 业务系统策略 &gt; 全局默认；下方未填写的字段将自动继承上层。</div>
          </n-form-item>
          <n-form-item v-if="timeoutPolicyForm.scopeType !== 'GLOBAL'" label="业务系统">
            <n-select
              v-model:value="timeoutPolicyForm.systemCode"
              :options="timeoutPolicySystemOptions"
              :disabled="!!editingTimeoutPolicy"
              filterable
              clearable
              placeholder="请选择业务系统"
              @update:value="onTimeoutSystemChange"
            />
            <div class="field-hint">来自“系统注册”数据，不支持手动录入。</div>
          </n-form-item>
          <n-form-item v-if="timeoutPolicyForm.scopeType === 'PROCESS' || timeoutPolicyForm.scopeType === 'NODE'" label="流程模板">
            <n-select
              v-model:value="timeoutPolicyForm.processKey"
              :options="timeoutDrawerProcessOptions"
              :disabled="!!editingTimeoutPolicy || !timeoutPolicyForm.systemCode"
              filterable
              clearable
              placeholder="请选择流程模板"
              @update:value="onTimeoutProcessChange"
            />
            <div class="field-hint">{{ timeoutPolicyForm.systemCode ? '根据所选业务系统过滤流程模板。' : '请先选择业务系统。' }}</div>
          </n-form-item>
          <n-form-item v-if="timeoutPolicyForm.scopeType === 'NODE'" label="节点">
            <n-select
              v-model:value="timeoutPolicyForm.nodeId"
              :options="timeoutNodeOptions"
              :disabled="!!editingTimeoutPolicy || !timeoutPolicyForm.processKey"
              :loading="timeoutNodesLoading"
              filterable
              placeholder="请选择节点"
            />
            <div class="field-hint">{{ timeoutPolicyForm.processKey ? '根据所选流程模板从数据库读取节点列表，不支持手动输入。' : '请先选择流程模板。' }}</div>
          </n-form-item>
          <div v-if="timeoutPolicyForm.scopeType === 'GLOBAL'" class="timeout-callout">全局默认策略作用于所有未单独配置的业务系统，业务系统字段固定为 GLOBAL。</div>

          <div class="drawer-section-title">到期与提醒</div>
          <div class="timeout-form-row">
            <n-form-item label="到期工时（工作小时）">
              <n-input v-model:value="timeoutPolicyForm.dueHours" placeholder="留空继承上层" />
              <div class="field-hint">按工作日历折算，例如 8 工作小时 ≈ 1 个工作日。</div>
            </n-form-item>
            <n-form-item label="超时提醒">
              <div class="timeout-switch-row">
                <n-switch v-model:value="timeoutPolicyForm.remindEnabled" />
                <span>{{ timeoutPolicyForm.remindEnabled ? '启用' : '停用' }}</span>
              </div>
            </n-form-item>
          </div>
          <div class="timeout-form-row" :class="{ 'timeout-form-disabled': !timeoutPolicyForm.remindEnabled }">
            <n-form-item label="最大提醒次数">
              <n-input v-model:value="timeoutPolicyForm.remindMaxCount" placeholder="0 表示不限制" />
              <div class="field-hint">0 表示不限制次数。</div>
            </n-form-item>
            <n-form-item label="提醒间隔（分钟）">
              <n-input v-model:value="timeoutPolicyForm.remindIntervalMinutes" placeholder="1~43200，默认 60" />
              <div class="field-hint">首次到期立即提醒，后续按该间隔重发。</div>
            </n-form-item>
          </div>

          <div class="drawer-section-title timeout-section-title">
            <span>超时升级</span>
            <n-switch v-model:value="timeoutPolicyForm.escalateEnabled" />
          </div>
          <template v-if="timeoutPolicyForm.escalateEnabled">
            <div class="timeout-form-row">
              <n-form-item label="升级对象">
                <n-select v-model:value="timeoutPolicyForm.escalateType" :options="TIMEOUT_ESCALATE_TYPE_OPTIONS" />
              </n-form-item>
              <n-form-item :label="timeoutPolicyForm.escalateType === 'leader' ? '向上层级' : '目标'">
                <n-input
                  v-if="timeoutPolicyForm.escalateType === 'leader'"
                  v-model:value="timeoutPolicyForm.escalateLevel"
                  placeholder="默认 1"
                />
                <n-input
                  v-else
                  v-model:value="timeoutPolicyForm.escalateTarget"
                  :placeholder="timeoutPolicyForm.escalateType === 'user' ? '如 zhangsan' : '如 DIRECTOR'"
                />
              </n-form-item>
            </div>
            <div class="field-hint timeout-section-hint">页面以结构化方式选择升级对象，后台再转换为参与者解析表达式，避免手写表达式。</div>
          </template>
          <div v-else class="field-hint timeout-section-hint">未开启升级；开启后可选择当前处理人的部门领导、指定人员或指定角色。</div>

          <div class="drawer-section-title timeout-section-title">
            <span>到期自动跳过 <span class="timeout-tag severe">严重</span></span>
            <n-switch v-if="timeoutPolicyForm.scopeType === 'NODE'" v-model:value="timeoutPolicyForm.autoSkipEnabled" />
          </div>
          <template v-if="timeoutPolicyForm.scopeType === 'NODE'">
            <div class="timeout-danger-callout">开启后，任务到达到期时间将被自动通过（跳过当前节点），并写入系统审批意见与审计日志。仅影响配置生效后新注册的超时任务，请谨慎开启。</div>
          </template>
          <div v-else class="field-hint timeout-section-hint">仅“节点策略”支持到期自动跳过，避免在流程/系统/全局范围误开启自动跳过。</div>
        </n-form>
        <template #footer>
          <n-space>
            <n-button @click="timeoutDrawerOpen = false">取消</n-button>
            <n-button type="primary" @click="onSaveTimeoutPolicy">保存策略</n-button>
          </n-space>
        </template>
      </n-drawer-content>
    </n-drawer>

    <!-- 生效策略预览抽屉 -->
    <n-drawer v-model:show="timeoutPreviewOpen" placement="right" :width="680">
      <n-drawer-content title="生效策略预览" :native-scrollbar="false">
        <div class="timeout-callout">选择一个业务系统、流程模板和节点，查看最终生效值及其来源。优先级：节点策略 → 流程策略 → 业务系统策略 → 全局默认。</div>
        <n-form label-placement="top" :show-feedback="false" class="drawer-form">
          <div class="timeout-form-row">
            <n-form-item label="业务系统">
              <n-select v-model:value="timeoutPreview.systemCode" :options="globalRegisteredSystemOptions" @update:value="onTimeoutPreviewSystemChange" />
            </n-form-item>
            <n-form-item label="流程模板">
              <n-select
                v-model:value="timeoutPreview.processKey"
                :options="timeoutPreviewProcessOptions"
                :disabled="timeoutPreview.systemCode === 'GLOBAL'"
                filterable
                clearable
                @update:value="onTimeoutPreviewProcessChange"
              />
            </n-form-item>
          </div>
          <n-form-item label="节点">
            <n-select
              v-model:value="timeoutPreview.nodeId"
              :options="timeoutPreviewNodeOptions"
              :disabled="!timeoutPreview.processKey"
              :loading="timeoutNodesLoading"
              clearable
              placeholder="可选，留空查看流程级及以下生效值"
              @update:value="loadTimeoutPreview"
            />
          </n-form-item>
        </n-form>
        <div class="table-scroll">
          <table class="data-table timeout-preview-table">
            <thead><tr><th>配置字段</th><th>生效值</th><th style="width: 110px;">来源</th></tr></thead>
            <tbody>
              <tr v-for="row in timeoutPreviewRows" :key="row.key">
                <td>{{ row.label }}</td>
                <td>{{ row.value }}</td>
                <td><span class="timeout-tag" :class="timeoutSourceClass(row.source)">{{ timeoutSourceLabel(row.source) }}</span></td>
              </tr>
            </tbody>
          </table>
        </div>
        <template #footer>
          <n-space><n-button type="primary" @click="timeoutPreviewOpen = false">关闭</n-button></n-space>
        </template>
      </n-drawer-content>
    </n-drawer>

    <!-- 待办推送配置抽屉 -->
    <n-drawer v-model:show="todoDrawerOpen" placement="right" :width="600">
      <n-drawer-content title="编辑待办推送配置" :native-scrollbar="false">
        <n-form label-placement="top" :show-feedback="false" class="drawer-form">
          <n-form-item label="系统编码">
            <n-select
              v-model:value="todoForm.systemCode"
              :options="todoSystemOptions"
              filterable
              clearable
              placeholder="留空表示 GLOBAL，可选已注册系统"
            />
            <div class="field-hint">数据来自“系统注册”；留空表示全局待办推送配置。</div>
          </n-form-item>
          <n-form-item label="待办推送接口 URL">
            <n-input v-model:value="todoForm.pushUrl" placeholder="接收 TASK_CREATED 事件的业务接口地址" />
            <div class="field-hint">流程任务创建后，BPM 通过 Outbox 异步推送待办到该地址。</div>
          </n-form-item>
          <n-form-item label="任务完成通知接口 URL">
            <n-input v-model:value="todoForm.completeUrl" placeholder="接收 TASK_COMPLETED 事件的业务接口地址" />
          </n-form-item>
          <n-form-item label="认证方式">
            <n-select v-model:value="todoForm.authType" :options="TODO_AUTH_OPTIONS" />
          </n-form-item>
          <n-form-item label="认证 Token">
            <n-input v-model:value="todoForm.authToken" type="password" show-password-on="click" placeholder="留空表示不修改已有 Token" />
            <div class="field-hint">Token 仅用于调用业务系统接口时的 Authorization 头。</div>
          </n-form-item>
          <n-form-item label="请求超时（毫秒）">
            <n-input v-model:value="todoForm.timeoutMs" placeholder="默认 3000" />
          </n-form-item>
          <n-form-item label="最大重试次数">
            <n-input v-model:value="todoForm.maxRetry" placeholder="默认 5" />
          </n-form-item>
          <n-form-item label="启用状态">
            <n-radio-group v-model:value="todoForm.enabled">
              <n-radio-button :value="true">启用</n-radio-button>
              <n-radio-button :value="false">停用</n-radio-button>
            </n-radio-group>
            <div class="field-hint">停用后不接收新的待办事件，已入 Outbox 的事件仍可按策略分发。</div>
          </n-form-item>
        </n-form>
        <template #footer>
          <n-space>
            <n-button @click="todoDrawerOpen = false">取消</n-button>
            <n-button type="primary" @click="onSaveTodoConfig">保存配置</n-button>
          </n-space>
        </template>
      </n-drawer-content>
    </n-drawer>

    <!-- 人员组织接口配置抽屉 -->
    <n-drawer v-model:show="identityDrawerOpen" placement="right" :width="620">
      <n-drawer-content title="新增 / 编辑人员组织接口" :native-scrollbar="false">
        <n-form label-placement="top" :show-feedback="false" class="drawer-form">
          <n-form-item label="系统编码">
            <n-select
              v-model:value="identityForm.systemCode"
              :options="identitySystemOptions"
              filterable
              placeholder="GLOBAL 表示全局默认，或选择已注册系统"
            />
            <div class="field-hint">数据来自“系统注册”；GLOBAL 表示全局默认接口配置。</div>
          </n-form-item>
          <n-form-item label="接口类型">
            <n-select v-model:value="identityForm.interfaceCode" :options="identityOptions" placeholder="选择人员组织接口类型" />
          </n-form-item>
          <n-form-item label="配置名称">
            <n-input v-model:value="identityForm.name" placeholder="便于识别该配置的名称" />
          </n-form-item>
          <n-form-item label="接口基础地址（baseUrl）">
            <n-input v-model:value="identityForm.baseUrl" placeholder="如 http://localhost:8889/mock/identity" />
          </n-form-item>
          <n-form-item label="接口路径（path）">
            <n-input v-model:value="identityForm.path" placeholder="如 /users/{userId}" />
            <div class="field-hint">路径中的 {userId} 等占位符会在调用时替换为实际参数。</div>
          </n-form-item>
          <n-form-item label="请求方法">
            <n-select v-model:value="identityForm.httpMethod" :options="HTTP_METHOD_OPTIONS" />
          </n-form-item>
          <n-form-item label="认证方式">
            <n-select v-model:value="identityForm.authType" :options="IDENTITY_AUTH_OPTIONS" />
          </n-form-item>
          <n-form-item label="认证用户名（BASIC）">
            <n-input v-model:value="identityForm.authUsername" placeholder="仅 BASIC 认证需要" />
          </n-form-item>
          <n-form-item label="认证凭据 / Token">
            <n-input v-model:value="identityForm.authSecret" type="password" show-password-on="click" placeholder="留空表示不修改已有凭据" />
          </n-form-item>
          <n-form-item label="连接超时（毫秒）">
            <n-input v-model:value="identityForm.connectTimeoutMs" placeholder="默认 3000" />
          </n-form-item>
          <n-form-item label="读取超时（毫秒）">
            <n-input v-model:value="identityForm.readTimeoutMs" placeholder="默认 5000" />
          </n-form-item>
          <n-form-item label="结果缓存（秒）">
            <n-input v-model:value="identityForm.cacheTtlSeconds" placeholder="默认 60，0 表示不缓存" />
          </n-form-item>
          <n-form-item label="字段映射（JSON）">
            <n-input v-model:value="identityForm.fieldMappingJson" type="textarea" :autosize="{ minRows: 3, maxRows: 8 }" placeholder='如 {"userId":"id","userName":"name"}' />
            <div class="field-hint">把外部接口返回字段映射为 BPM 人员字段；留空使用默认映射。</div>
          </n-form-item>
          <n-form-item label="启用状态">
            <n-radio-group v-model:value="identityForm.enabled">
              <n-radio-button :value="true">启用</n-radio-button>
              <n-radio-button :value="false">停用</n-radio-button>
            </n-radio-group>
          </n-form-item>
        </n-form>
        <template #footer>
          <n-space>
            <n-button @click="identityDrawerOpen = false">取消</n-button>
            <n-button @click="onTestIdentity">连通测试</n-button>
            <n-button type="primary" @click="onSaveIdentity">保存接口配置</n-button>
          </n-space>
        </template>
      </n-drawer-content>
    </n-drawer>

    <!-- 待办代理抽屉 -->
    <n-drawer v-model:show="agentDrawerOpen" placement="right" :width="620">
      <n-drawer-content title="编辑待办代理" :native-scrollbar="false">
        <n-form label-placement="top" :show-feedback="false" class="drawer-form">
          <n-form-item label="作用域类型">
            <n-select v-model:value="agentForm.scopeType" :options="AGENT_SCOPE_OPTIONS" @update:value="onAgentScopeTypeChange" />
          </n-form-item>
          <n-form-item label="作用域键">
            <n-select
              v-if="agentForm.scopeType === 'SYSTEM'"
              v-model:value="agentForm.scopeKey"
              :options="agentScopeKeyOptions"
              filterable
              placeholder="请选择已注册系统"
              @update:value="onAgentScopeKeyChange"
            />
            <n-input v-else v-model:value="agentForm.scopeKey" :disabled="agentForm.scopeType === 'GLOBAL'" placeholder="GLOBAL / processKey" />
            <div class="field-hint">{{ agentForm.scopeType === 'SYSTEM' ? '数据来自“系统注册”，并与下方系统编码保持一致。' : agentForm.scopeType === 'GLOBAL' ? '全局作用域固定为 GLOBAL。' : '流程作用域填写 processKey。' }}</div>
          </n-form-item>
          <n-form-item label="系统编码">
            <n-select
              v-model:value="agentForm.systemCode"
              :options="agentSystemOptions"
              filterable
              clearable
              placeholder="可选，从系统注册中选择"
              @update:value="onAgentSystemCodeChange"
            />
            <div class="field-hint">数据来自“系统注册”；作用域类型为 SYSTEM 时必选并自动回填。</div>
          </n-form-item>
          <n-form-item label="流程 Key">
            <n-input v-model:value="agentForm.processKey" placeholder="processKey，可选" />
          </n-form-item>
          <n-form-item label="外部查询接口 URL">
            <n-input v-model:value="agentForm.endpoint" placeholder="BPM 以 POST JSON 调用该地址查询代理人" />
            <div class="field-hint">接口接收业务参数并返回代理办理人列表。</div>
          </n-form-item>
          <n-form-item label="认证方式">
            <n-select v-model:value="agentForm.authType" :options="AGENT_AUTH_OPTIONS" />
          </n-form-item>
          <n-form-item label="认证凭据 / Token">
            <n-input v-model:value="agentForm.authToken" type="password" show-password-on="click" placeholder="留空表示不修改已有凭据" />
          </n-form-item>
          <n-form-item label="请求超时（毫秒）">
            <n-input v-model:value="agentForm.timeoutMs" placeholder="默认 3000" />
          </n-form-item>
          <n-form-item label="查询缓存（秒）">
            <n-input v-model:value="agentForm.cacheTtlSeconds" placeholder="默认 60" />
          </n-form-item>
          <n-form-item label="降级策略">
            <n-select v-model:value="agentForm.fallback" :options="AGENT_FALLBACK_OPTIONS" />
            <div class="field-hint">外部查询失败时的处理方式：保持原办理人或返回空代理列表。</div>
          </n-form-item>
          <n-form-item label="启用状态">
            <n-radio-group v-model:value="agentForm.enabled">
              <n-radio-button :value="true">启用</n-radio-button>
              <n-radio-button :value="false">停用</n-radio-button>
            </n-radio-group>
            <div class="field-hint">停用后流程查询代理人时直接按降级策略返回。</div>
          </n-form-item>
        </n-form>
        <template #footer>
          <n-space>
            <n-button @click="agentDrawerOpen = false">取消</n-button>
            <n-button type="primary" @click="onSaveAgentConfig">保存待办代理</n-button>
          </n-space>
        </template>
      </n-drawer-content>
    </n-drawer>

    <!-- 接入示例抽屉 -->
    <n-drawer v-model:show="exampleDrawerOpen" placement="right" :width="780">
      <n-drawer-content :title="`接入示例 - ${String(exampleSystem?.systemCode || '')}`" :native-scrollbar="false">
        <div class="hint">调用顺序：先用系统接入的 appKey/appSecret 调用 <span class="mono">POST /api/v1/auth/token</span> 换取 accessToken，再在业务接口请求头携带 <span class="mono">Authorization: Bearer &lt;accessToken&gt;</span>。username 表示当前处理人，不是访问凭证；Token 过期或失效返回 401 时请重新换取。</div>
        <div class="toolbar">
          <n-button
            v-for="ex in EXAMPLE_TABS"
            :key="ex.key"
            size="small"
            :type="exampleTab === ex.key ? 'primary' : 'default'"
            @click="exampleTab = ex.key"
          >{{ ex.label }}</n-button>
        </div>
        <template v-if="currentExample">
          <div class="drawer-section-title">{{ currentExample.title }}</div>
          <div class="example-endpoint mono">{{ currentExample.method }} {{ currentExample.path }}</div>
          <div class="drawer-section-title">请求头</div>
          <pre class="code-sample">{{ currentExample.headers }}</pre>
          <div class="drawer-section-title">{{ currentExample.requestLabel }}</div>
          <pre class="code-sample">{{ currentExample.request }}</pre>
          <div class="drawer-section-title">出参样例</div>
          <pre class="code-sample">{{ currentExample.response }}</pre>
        </template>
      </n-drawer-content>
    </n-drawer>
  </div>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch, type Ref } from 'vue'
import {
  NAlert, NButton, NCard, NDrawer, NDrawerContent, NForm, NFormItem, NInput, NPagination,
  NRadioButton, NRadioGroup, NSelect, NSpace, NSwitch
} from 'naive-ui'
import {
  createSystemCategory, deleteConfigItem, deleteIdentityInterface, deleteNotifyPolicy, deleteSystemCategory,
  deleteTimeoutPolicy, dispatchTodo,
  ensureDefaultCalendar, getAgentConfig, getCalendarConfig,
  getNotifyChannelSettings, getNotifyPolicy, getTimeoutPolicy, getTodoConfig, getTodoMonitor, issueAdminToken, listAdminSystems, listAdminTokens,
  listAgentAudit, listConfigAudit, listConfigItems, listConfigKeys, listIdentityCatalog, listIdentityInterfaces, listNotifyLogs,
  listNotifyPolicies, listNotifyTemplates, listProcessTemplateOptions, listSystemCategories, listTimeoutPolicies,
  listTimeoutProcessNodes, listTodoEvents, queryAgent, refreshConfigCache,
  registerAdminSystem, resolveConfig,
  retryNotifyLog, revokeAdminToken, rollbackConfigItem, rotateAdminToken, rotateAppSecret, saveAgentConfig,
  saveConfigItem, saveHolidaySource, saveIdentityInterface, saveNotifyChannelSettings, saveNotifyPolicy, saveNotifyTemplate,
  saveTimeoutPolicy, saveTodoConfig, saveWorkCalendar, syncHolidays, testAgentConfig, testIdentityInterface, testPushTodo,
  testSendNotify, updateAdminSystem, updateSystemCategory
} from '@/api/systemConfig'

export type SystemConfigTab = 'system-categories' | 'systems' | 'config' | 'notify' | 'timeout' | 'todo' | 'identity' | 'agent'
const SECTION_TITLES: Record<SystemConfigTab, string> = {
  'system-categories': '系统注册',
  systems: '系统接入',
  config: '参数配置',
  notify: '消息通知',
  timeout: '超时配置',
  todo: '待办推送',
  identity: '人员组织接口',
  agent: '待办代理'
}

const SCOPE_TYPE_OPTIONS = [
  { label: '全局（GLOBAL）', value: 'GLOBAL' },
  { label: '系统（SYSTEM）', value: 'SYSTEM' },
  { label: '流程（PROCESS）', value: 'PROCESS' },
  { label: '节点（NODE）', value: 'NODE' }
]
const VALUE_TYPE_OPTIONS = [
  { label: '字符串（STRING）', value: 'STRING' },
  { label: 'JSON', value: 'JSON' },
  { label: '数字（NUMBER）', value: 'NUMBER' },
  { label: '布尔值（BOOLEAN）', value: 'BOOLEAN' },
  { label: '敏感值（SECRET）', value: 'SECRET' }
]
const CHANNEL_OPTIONS = [
  { label: '邮件（EMAIL）', value: 'EMAIL' },
  { label: '钉钉（DINGTALK）', value: 'DINGTALK' }
]
const NOTIFY_TEMPLATE_TYPE_OPTIONS = [
  { label: '待办通知（TODO_NOTIFY）', value: 'TODO_NOTIFY', plainLabel: '待办通知' },
  { label: '超时提醒（TIMEOUT_REMIND）', value: 'TIMEOUT_REMIND', plainLabel: '超时提醒' },
  { label: '超时升级（TIMEOUT_ESCALATE）', value: 'TIMEOUT_ESCALATE', plainLabel: '超时升级' },
  { label: '超时自动通过（TIMEOUT_AUTO_PASS）', value: 'TIMEOUT_AUTO_PASS', plainLabel: '超时自动通过' }
]
const TIMEOUT_SCOPE_OPTIONS = [
  { label: '节点策略', value: 'NODE' },
  { label: '流程策略', value: 'PROCESS' },
  { label: '系统策略', value: 'SYSTEM' },
  { label: '全局默认', value: 'GLOBAL' }
]
const TIMEOUT_SCOPE_FILTER_OPTIONS = [{ label: '全部', value: '' }, ...TIMEOUT_SCOPE_OPTIONS]
const TIMEOUT_ESCALATE_TYPE_OPTIONS = [
  { label: '当前处理人的部门领导', value: 'leader' },
  { label: '指定人员', value: 'user' },
  { label: '指定角色', value: 'role' }
]
const TIMEOUT_PREVIEW_FIELDS = [
  { key: 'dueHours', label: '到期工时' },
  { key: 'remindEnabled', label: '超时提醒' },
  { key: 'remindMaxCount', label: '最大提醒次数' },
  { key: 'remindIntervalMinutes', label: '提醒间隔（分钟）' },
  { key: 'escalateEnabled', label: '超时升级' },
  { key: 'escalateType', label: '升级对象类型' },
  { key: 'escalateTarget', label: '升级对象目标' },
  { key: 'escalateLevel', label: '向上层级' },
  { key: 'autoSkipEnabled', label: '到期自动跳过' }
]
const CALENDAR_WEEKDAY_LABELS = ['一', '二', '三', '四', '五', '六', '日']
const CALENDAR_WEEKDAY_OPTIONS = [
  { label: '周一', value: 1 }, { label: '周二', value: 2 }, { label: '周三', value: 3 },
  { label: '周四', value: 4 }, { label: '周五', value: 5 }, { label: '周六', value: 6 }, { label: '周日', value: 7 }
]
const CALENDAR_DAY_TYPE_OPTIONS = [
  { label: '节假日休息', value: 'holiday' },
  { label: '调休上班', value: 'makeup' }
]
const HOLIDAY_SOURCE_OPTIONS = [
  { label: '手工维护（MANUAL）', value: 'MANUAL' },
  { label: '接口同步（API）', value: 'API' }
]
const TODO_AUTH_OPTIONS = [
  { label: '无认证（NONE）', value: 'NONE' },
  { label: 'Bearer Token（BEARER）', value: 'BEARER' }
]
const HTTP_METHOD_OPTIONS = [
  { label: 'GET', value: 'GET' },
  { label: 'POST', value: 'POST' }
]
const IDENTITY_AUTH_OPTIONS = [
  { label: '无认证（NONE）', value: 'NONE' },
  { label: 'Bearer Token（BEARER）', value: 'BEARER' },
  { label: 'Basic 认证（BASIC）', value: 'BASIC' },
  { label: '自定义 Header（HEADER）', value: 'HEADER' }
]
const AGENT_SCOPE_OPTIONS = [
  { label: '全局（GLOBAL）', value: 'GLOBAL' },
  { label: '系统（SYSTEM）', value: 'SYSTEM' },
  { label: '流程（PROCESS）', value: 'PROCESS' }
]
const AGENT_AUTH_OPTIONS = [
  { label: '无认证（NONE）', value: 'NONE' },
  { label: 'Bearer Token（BEARER）', value: 'BEARER' },
  { label: 'Basic 认证（BASIC）', value: 'BASIC' },
  { label: '自定义 Header（HEADER）', value: 'HEADER' }
]
const AGENT_FALLBACK_OPTIONS = [
  { label: '保持原办理人（KEEP_ASSIGNEE）', value: 'KEEP_ASSIGNEE' },
  { label: '返回空列表（EMPTY）', value: 'EMPTY' }
]
const TOKEN_TYPE_OPTIONS = [
  { label: '长期静态 Token（STATIC）', value: 'STATIC' },
  { label: '短期访问 Token（ACCESS）', value: 'ACCESS' }
]

interface Pager<T> {
  page: number
  pageSize: number
  readonly total: number
  readonly items: T[]
}

function usePager<T>(source: Ref<T[]>, defaultSize = 10): Pager<T> {
  const page = ref(1)
  const pageSize = ref(defaultSize)
  const total = computed(() => source.value.length)
  const items = computed(() => {
    const start = (page.value - 1) * pageSize.value
    return source.value.slice(start, start + pageSize.value)
  })
  watch([total, pageSize], () => {
    const maxPage = Math.max(1, Math.ceil(total.value / pageSize.value))
    if (page.value > maxPage) page.value = maxPage
  }, { immediate: true })
  return reactive({ page, pageSize, total, items }) as unknown as Pager<T>
}

const props = withDefaults(defineProps<{ tab?: SystemConfigTab }>(), { tab: 'systems' })
const sectionTitle = computed(() => `系统设置 - ${SECTION_TITLES[props.tab]}`)
const feedback = ref('')
const formatTime = (v: unknown): string => (v ? String(v).replace('T', ' ').slice(0, 19) : '-')

function ok(message: string): void {
  feedback.value = message
}
function fail(e: unknown): void {
  feedback.value = `操作失败：${e instanceof Error ? e.message : String(e)}`
}

// ---- Q-19 系统注册（原流程所属系统，主数据来源 act_system）----
const categories = ref<Record<string, unknown>[]>([])
const processTemplates = ref<Record<string, unknown>[]>([])
const categoryDrawerOpen = ref(false)
const editingCategoryId = ref('')
const categoryForm = reactive<Record<string, string>>({ sysCode: '', sysName: '', status: '1' })
const GLOBAL_SYSTEM_OPTION = { label: '全局（GLOBAL）', value: 'GLOBAL' }
const registeredSystemOptions = computed(() =>
  categories.value.map((c) => ({
    label: `${String(c.sysName || c.sysCode || '')}（${String(c.sysCode || '')}${c.enabled === false ? '·已停用' : ''}）`,
    value: String(c.sysCode)
  }))
)
const globalRegisteredSystemOptions = computed(() => [GLOBAL_SYSTEM_OPTION, ...registeredSystemOptions.value])
function withCurrentSystemOption(
  options: Array<{ label: string; value: string; disabled?: boolean }>,
  current: unknown
): Array<{ label: string; value: string; disabled?: boolean }> {
  const value = String(current ?? '').trim()
  if (!value || options.some((o) => o.value === value)) return options
  return [...options, { label: `未注册（${value}）`, value, disabled: true }]
}
const categorySelectOptions = computed(() =>
  categories.value.map((c) => ({
    label: `${String(c.sysName || '')}（${String(c.sysCode || '')}${c.enabled === false ? '·已停用' : ''}）`,
    value: String(c.id)
  }))
)

async function loadCategories(): Promise<void> {
  try {
    categories.value = await listSystemCategories()
  } catch (e) { fail(e) }
}
function resetCategoryForm(): void {
  editingCategoryId.value = ''
  Object.assign(categoryForm, { sysCode: '', sysName: '', status: '1' })
}
function openCategoryDrawer(c?: Record<string, unknown>): void {
  if (c) {
    editingCategoryId.value = String(c.id)
    Object.assign(categoryForm, {
      sysCode: String(c.sysCode || ''), sysName: String(c.sysName || ''), status: c.enabled === false ? '0' : '1'
    })
  } else {
    resetCategoryForm()
  }
  categoryDrawerOpen.value = true
}
async function submitCategory(): Promise<void> {
  if (!categoryForm.sysName.trim() || !categoryForm.sysCode.trim()) {
    fail(new Error('系统名称和编码不能为空'))
    return
  }
  try {
    const body = { sysName: categoryForm.sysName.trim(), sysCode: categoryForm.sysCode.trim(), status: categoryForm.status }
    if (editingCategoryId.value) {
      await updateSystemCategory(editingCategoryId.value, body)
      ok('系统注册已更新')
    } else {
      await createSystemCategory(body)
      ok('系统已注册')
    }
    categoryDrawerOpen.value = false
    await loadCategories()
    await loadProcessTemplates()
  } catch (e) { fail(e) }
}
async function onDeleteCategory(c: Record<string, unknown>): Promise<void> {
  try {
    await deleteSystemCategory(String(c.id))
    ok('系统注册已删除')
    await loadCategories()
  } catch (e) { fail(e) }
}
async function loadProcessTemplates(): Promise<void> {
  try {
    processTemplates.value = await listProcessTemplateOptions()
  } catch (e) { fail(e) }
}
async function ensureGrantOptions(): Promise<void> {
  const tasks: Promise<void>[] = []
  if (categories.value.length === 0) {
    tasks.push(listSystemCategories().then((r) => { categories.value = r }).catch((e) => fail(e)))
  }
  if (processTemplates.value.length === 0) {
    tasks.push(listProcessTemplateOptions().then((r) => { processTemplates.value = r }).catch((e) => fail(e)))
  }
  await Promise.all(tasks)
}
function formatGrantSummary(s: Record<string, unknown>): string {
  const cats = Array.isArray(s.categoryIds) ? (s.categoryIds as string[]) : []
  const procs = Array.isArray(s.processKeys) ? (s.processKeys as string[]) : []
  if (cats.length === 0 && procs.length === 0) return '未配置（不限制）'
  const parts: string[] = []
  if (cats.length > 0) {
    const names = cats.map((id) => {
      const c = categories.value.find((item) => String(item.id) === String(id))
      return c ? `${String(c.sysName)}(${String(c.sysCode)})` : id
    })
    parts.push(`系统：${names.join('、')}`)
  }
  if (procs.length > 0) parts.push(`流程：${procs.join('、')}`)
  return parts.join('；')
}
function formatTokenGrant(t: Record<string, unknown>): string {
  const cats = Array.isArray(t.categoryIds) ? (t.categoryIds as string[]) : []
  const procs = Array.isArray(t.processKeys) ? (t.processKeys as string[]) : []
  if (cats.length === 0 && procs.length === 0) return '继承凭证授权'
  const parts: string[] = []
  if (cats.length > 0) parts.push(`系统：${cats.join('、')}`)
  if (procs.length > 0) parts.push(`流程：${procs.join('、')}`)
  return parts.join('；')
}

// ---- Q-19 系统接入（原业务系统接入） ----
const systems = ref<Record<string, unknown>[]>([])
const editingSystemCode = ref('')
const systemForm = reactive<Record<string, any>>({
  systemCode: '', systemName: '', categoryIds: [], processKeys: [], contact: '', allowedScopes: '',
  tokenTtlMinutes: '60', ipWhitelist: '', status: 'ENABLED'
})
const oneTimeSecret = ref<Record<string, unknown> | null>(null)
const systemDrawerOpen = ref(false)
const tokenDrawerOpen = ref(false)
const selectedSystem = ref('')
const tokens = ref<Record<string, unknown>[]>([])
const tokenForm = reactive<Record<string, any>>({
  tokenType: 'STATIC', scopes: '', ttlMinutes: '', grantMode: 'inherit', categoryIds: [], processKeys: []
})
const systemDrawerTitle = computed(() =>
  editingSystemCode.value && editingSystemCode.value === systemForm.systemCode ? '编辑系统接入' : '接入系统'
)
const systemFormCodeOptions = computed(() => {
  const options = categories.value
    .filter((c) => c.enabled !== false)
    .map((c) => ({
      label: `${String(c.sysName || c.sysCode || '')}（${String(c.sysCode || '')}）`,
      value: String(c.sysCode)
    }))
  const current = String(systemForm.systemCode || '')
  if (editingSystemCode.value && current && !options.some((o) => o.value === current)) {
    return [...options, { label: `未注册（${current}）`, value: current }]
  }
  return options
})
const systemProcessOptions = computed(() => {
  const allowed = new Set((Array.isArray(systemForm.categoryIds) ? systemForm.categoryIds : []).map(String))
  return processTemplates.value
    .filter((p) => p.systemId != null && allowed.has(String(p.systemId)))
    .map((p) => ({
      label: `${String(p.processName || p.processKey)}（${String(p.processKey)}${p.version ? ` · v${String(p.version)}` : ''}）`,
      value: String(p.processKey)
    }))
})
function onSystemCategoriesChange(): void {
  const allowed = new Set(systemProcessOptions.value.map((o) => o.value))
  systemForm.processKeys = (Array.isArray(systemForm.processKeys) ? systemForm.processKeys : []).filter((k: string) => allowed.has(String(k)))
}

// ---- Token 授权范围（按系统接入授权过滤）----
const selectedAccessSystem = computed(() =>
  systems.value.find((s) => String(s.systemCode) === selectedSystem.value)
)
const accessGrantedCategoryIds = computed(() =>
  new Set((Array.isArray(selectedAccessSystem.value?.categoryIds) ? selectedAccessSystem.value!.categoryIds as string[] : []).map(String))
)
const tokenCategoryOptions = computed(() => {
  const allowed = accessGrantedCategoryIds.value
  return categorySelectOptions.value.filter((o) => allowed.size === 0 || allowed.has(o.value))
})
const tokenProcessOptions = computed(() => {
  const selected = new Set((Array.isArray(tokenForm.categoryIds) ? tokenForm.categoryIds : []).map(String))
  if (selected.size === 0) return []
  const accessAllowed = accessGrantedCategoryIds.value
  return processTemplates.value
    .filter((p) => p.systemId != null && selected.has(String(p.systemId))
      && (accessAllowed.size === 0 || accessAllowed.has(String(p.systemId))))
    .map((p) => ({
      label: `${String(p.processName || p.processKey)}（${String(p.processKey)}${p.version ? ` · v${String(p.version)}` : ''}）`,
      value: String(p.processKey)
    }))
})
function onTokenCategoriesChange(): void {
  const allowed = new Set(tokenProcessOptions.value.map((o) => o.value))
  tokenForm.processKeys = (Array.isArray(tokenForm.processKeys) ? tokenForm.processKeys : []).filter((k: string) => allowed.has(String(k)))
}

async function loadSystems(): Promise<void> {
  try {
    systems.value = await listAdminSystems()
  } catch (e) { fail(e) }
}
function resetSystemForm(): void {
  editingSystemCode.value = ''
  Object.assign(systemForm, {
    systemCode: '', systemName: '', categoryIds: [], processKeys: [], contact: '', allowedScopes: '',
    tokenTtlMinutes: '60', ipWhitelist: '', status: 'ENABLED'
  })
}
function onSystemCodeChange(code: string): void {
  const hit = categories.value.find((c) => String(c.sysCode) === String(code))
  systemForm.systemName = hit ? String(hit.sysName || '') : ''
}
function editSystem(s: Record<string, unknown>): void {
  editingSystemCode.value = String(s.systemCode)
  const categoryIds = Array.isArray(s.categoryIds) ? [...(s.categoryIds as string[])] : []
  const rawProcessKeys = Array.isArray(s.processKeys) ? [...(s.processKeys as string[])] : []
  const allowedProcessKeys = new Set(
    processTemplates.value
      .filter((p) => p.systemId != null && categoryIds.map(String).includes(String(p.systemId)))
      .map((p) => String(p.processKey))
  )
  const processKeys = categoryIds.length > 0
    ? rawProcessKeys.filter((k) => allowedProcessKeys.has(String(k)))
    : rawProcessKeys
  const registered = categories.value.find((c) => String(c.sysCode) === String(s.systemCode))
  Object.assign(systemForm, {
    systemCode: String(s.systemCode || ''), systemName: registered ? String(registered.sysName || '') : String(s.systemName || ''),
    categoryIds, processKeys, contact: String(s.contact || ''),
    allowedScopes: String(s.allowedScopes || ''), tokenTtlMinutes: String(s.tokenTtlMinutes ?? 60),
    ipWhitelist: String(s.ipWhitelist || ''), status: String(s.status || 'ENABLED')
  })
}
async function openSystemDrawer(s?: Record<string, unknown>): Promise<void> {
  if (categories.value.length === 0) await loadCategories()
  await ensureGrantOptions()
  if (s) editSystem(s)
  else resetSystemForm()
  systemDrawerOpen.value = true
}
async function submitSystem(): Promise<void> {
  try {
    if (!String(systemForm.systemCode || '').trim()) throw new Error('请选择已注册系统')
    if (!String(systemForm.systemName || '').trim()) throw new Error('请先在“系统注册”中维护系统名称')
    const editing = !!(editingSystemCode.value && editingSystemCode.value === systemForm.systemCode)
    const categoryIds = Array.isArray(systemForm.categoryIds) ? [...systemForm.categoryIds] : []
    const processKeys = Array.isArray(systemForm.processKeys) ? [...systemForm.processKeys] : []
    if (categoryIds.length === 0) {
      fail(new Error('请至少选择一个授权系统'))
      return
    }
    const allowedProcess = new Set(systemProcessOptions.value.map((o) => o.value))
    if (processKeys.some((k: string) => !allowedProcess.has(String(k)))) {
      fail(new Error('授权流程模板必须属于已选择的授权系统'))
      return
    }
    const body: Record<string, unknown> = {
      systemCode: systemForm.systemCode,
      systemName: systemForm.systemName,
      categoryIds,
      processKeys,
      contact: systemForm.contact,
      allowedScopes: systemForm.allowedScopes,
      tokenTtlMinutes: systemForm.tokenTtlMinutes ? Number(systemForm.tokenTtlMinutes) : undefined,
      ipWhitelist: systemForm.ipWhitelist,
      status: systemForm.status
    }
    if (editing) {
      await updateAdminSystem(editingSystemCode.value, body)
      ok('系统接入已更新')
    } else {
      const created = await registerAdminSystem(body)
      oneTimeSecret.value = { appKey: created.appKey, appSecret: created.appSecret }
      ok('系统接入已完成（一次性 appSecret 见下方提示）')
      resetSystemForm()
    }
    systemDrawerOpen.value = false
    await loadSystems()
  } catch (e) { fail(e) }
}
async function onRotateSecret(code: string): Promise<void> {
  try {
    const r = await rotateAppSecret(code)
    oneTimeSecret.value = { appKey: r.appKey, appSecret: r.appSecret }
    ok(`已轮换 ${code} 的 AppSecret`)
  } catch (e) { fail(e) }
}
async function loadTokens(code: string): Promise<void> {
  selectedSystem.value = code
  try { tokens.value = await listAdminTokens(code) } catch (e) { fail(e) }
}
async function openTokenDrawer(code: string): Promise<void> {
  selectedSystem.value = code
  Object.assign(tokenForm, {
    tokenType: 'STATIC', scopes: '', ttlMinutes: '', grantMode: 'inherit', categoryIds: [], processKeys: []
  })
  tokenDrawerOpen.value = true
  await Promise.all([loadTokens(code), ensureGrantOptions()])
}
async function onIssueToken(): Promise<void> {
  try {
    const body: Record<string, unknown> = { tokenType: tokenForm.tokenType || 'STATIC' }
    if (tokenForm.scopes) body.scopes = tokenForm.scopes
    if (tokenForm.ttlMinutes) body.ttlMinutes = Number(tokenForm.ttlMinutes)
    if (tokenForm.grantMode === 'custom') {
      const categoryIds = Array.isArray(tokenForm.categoryIds) ? [...tokenForm.categoryIds] : []
      const processKeys = Array.isArray(tokenForm.processKeys) ? [...tokenForm.processKeys] : []
      if (categoryIds.length === 0) {
        fail(new Error('收窄授权时请至少选择一个授权系统'))
        return
      }
      const allowedProcess = new Set(tokenProcessOptions.value.map((o) => o.value))
      if (processKeys.some((k: string) => !allowedProcess.has(String(k)))) {
        fail(new Error('Token 授权流程模板必须属于已选择的授权系统'))
        return
      }
      body.categoryIds = categoryIds
      body.processKeys = processKeys
    }
    const r = await issueAdminToken(selectedSystem.value, body)
    oneTimeSecret.value = { token: r.token }
    ok('Token 已签发（明文仅展示一次）')
    await loadTokens(selectedSystem.value)
  } catch (e) { fail(e) }
}
async function onRotateToken(id: string): Promise<void> {
  try {
    const r = await rotateAdminToken(id)
    oneTimeSecret.value = { token: r.token }
    ok('Token 已轮换')
    await loadTokens(selectedSystem.value)
  } catch (e) { fail(e) }
}
async function onRevokeToken(id: string): Promise<void> {
  try {
    await revokeAdminToken(id)
    ok('Token 已吊销')
    await loadTokens(selectedSystem.value)
  } catch (e) { fail(e) }
}
function tokenStatusLabel(t: Record<string, unknown>): string {
  const status = String(t.status || '')
  if (status !== 'ACTIVE' || !t.expiresAt) return status
  const raw = t.expiresAt
  const ts = typeof raw === 'number'
    ? raw
    : new Date(String(raw).replace(' ', 'T')).getTime()
  return !Number.isNaN(ts) && ts <= Date.now() ? 'EXPIRED（已过期）' : status
}

// ---- 接入示例（系统接入 → Token 获取 + 业务接口调用）----
type ExampleKey = 'token' | 'tasks' | 'submit' | 'back' | 'transfer'
const EXAMPLE_TABS: Array<{ key: ExampleKey; label: string }> = [
  { key: 'token', label: '1. 获取 Token' },
  { key: 'tasks', label: '2. 查询待办' },
  { key: 'submit', label: '3. 提交任务' },
  { key: 'back', label: '4. 退回任务' },
  { key: 'transfer', label: '5. 转办任务' }
]
const exampleDrawerOpen = ref(false)
const exampleSystem = ref<Record<string, unknown> | null>(null)
const exampleTab = ref<ExampleKey>('token')
function openExampleDrawer(s: Record<string, unknown>): void {
  exampleSystem.value = s
  exampleTab.value = 'token'
  exampleDrawerOpen.value = true
}
const currentExample = computed(() => {
  const sys = exampleSystem.value || {}
  const systemCode = String(sys.systemCode || '')
  const appKey = String(sys.appKey || '<appKey>')
  const scopes = String(sys.allowedScopes || '*')
  const ttl = Number(sys.tokenTtlMinutes || 60)
  const authHeader = 'Authorization: Bearer <accessToken>'
  const postHeaders = `${authHeader}\nContent-Type: application/json`
  const procInstance = {
    procInstId: 'PI-2026-0001',
    procDefId: 'leave_apply:1:1001',
    procName: '请假申请',
    startUser: 'zhangsan',
    submitUser: 'zhangsan',
    startTime: '2026-12-23 10:00:00',
    curNode: '部门审批',
    curNodeId: 'UserTask_Approve',
    currUser: 'lisi',
    runStat: 'RUNNING',
    busKey: 'BIZ-2026-0001'
  }
  const examples: Record<ExampleKey, {
    title: string; method: string; path: string; headers: string; requestLabel: string; request: string; response: string
  }> = {
    token: {
      title: '步骤 1：用 appKey + appSecret 换取 Access Token',
      method: 'POST',
      path: '/api/v1/auth/token',
      headers: 'Content-Type: application/json',
      requestLabel: '入参（JSON Body）',
      request: JSON.stringify({ appKey, appSecret: '<appSecret>' }, null, 2),
      response: JSON.stringify({
        code: 0,
        data: {
          tokenType: 'Bearer',
          accessToken: 'bpm_at_xxxxxxxxxxxxxxxx',
          tokenId: 'b8c1f0e2-xxxx-xxxx-xxxx-xxxxxxxxxxxx',
          systemCode,
          expiresIn: ttl,
          expiresAt: 1797993000000,
          scopes
        },
        message: 'ok'
      }, null, 2)
    },
    tasks: {
      title: '步骤 2：携带 Token 查询我的待办',
      method: 'GET',
      path: '/api/v1/flow/tasks?username=zhangsan&procDefId=leave_apply&busKey=BIZ-2026-0001&pageNum=1&pageSize=10',
      headers: authHeader,
      requestLabel: '入参（Query 参数）',
      request: JSON.stringify({
        username: 'zhangsan',
        procDefId: 'leave_apply',
        busKey: 'BIZ-2026-0001',
        pageNum: 1,
        pageSize: 10
      }, null, 2),
      response: JSON.stringify({
        code: 0,
        data: {
          list: [{
            taskId: 'T-1001',
            procInstId: 'PI-2026-0001',
            procDefId: 'leave_apply:1:1001',
            taskName: '部门审批',
            assignee: 'zhangsan',
            busKey: 'BIZ-2026-0001'
          }],
          total: 1,
          pageNum: 1,
          pageSize: 10
        },
        message: 'ok'
      }, null, 2)
    },
    submit: {
      title: '步骤 3：提交任务',
      method: 'POST',
      path: '/api/v1/flow/tasks/T-1001/submit',
      headers: postHeaders,
      requestLabel: '入参（JSON Body）',
      request: JSON.stringify({
        username: 'zhangsan',
        actDefId: 'UserTask_Approve',
        destinationNodeId: 'UserTask_Finance',
        variables: { approve: true, comment: '同意' }
      }, null, 2),
      response: JSON.stringify({ code: 0, data: procInstance, message: 'ok' }, null, 2)
    },
    back: {
      title: '步骤 4：退回任务到指定节点',
      method: 'POST',
      path: '/api/v1/flow/tasks/T-1001/back',
      headers: postHeaders,
      requestLabel: '入参（JSON Body）',
      request: JSON.stringify({
        username: 'zhangsan',
        targetNodeId: 'UserTask_Apply',
        variables: { comment: '资料不完整，退回修改' }
      }, null, 2),
      response: JSON.stringify({ code: 0, data: procInstance, message: 'ok' }, null, 2)
    },
    transfer: {
      title: '步骤 5：转办任务给其他处理人',
      method: 'POST',
      path: '/api/v1/flow/tasks/T-1001/transfer',
      headers: postHeaders,
      requestLabel: '入参（JSON Body）',
      request: JSON.stringify({
        procInstId: 'PI-2026-0001',
        targetUserId: 'lisi'
      }, null, 2),
      response: JSON.stringify({ code: 0, data: true, message: 'ok' }, null, 2)
    }
  }
  return examples[exampleTab.value]
})

// ---- Q-20 配置中心 ----
const configFilter = reactive({ scopeType: '', configKey: '' })
const configItems = ref<Record<string, unknown>[]>([])
const configAudit = ref<Record<string, unknown>[]>([])
const configKeyDefs = ref<Record<string, any>[]>([])
const configDrawerOpen = ref(false)
const resolveDrawerOpen = ref(false)
const configEditingId = ref('')
const configForm = reactive<Record<string, any>>({
  scopeType: 'GLOBAL', scopeKey: 'GLOBAL', configKey: '', value: '', valueType: 'NUMBER', description: '', secret: false, enabled: true
})
const resolveForm = reactive({ key: '', systemCode: '', processKey: '', nodeId: '' })
const editableConfigKeyDefs = computed(() => configKeyDefs.value.filter((d) => d.editableInConfigCenter === true))
const configKeyOptions = computed(() => editableConfigKeyDefs.value.map((d) => ({
  label: `${String(d.configKey)}（${String(d.label || '')}）`,
  value: String(d.configKey)
})))
const allConfigKeyOptions = computed(() => configKeyDefs.value.map((d) => ({
  label: `${String(d.configKey)}（${String(d.label || '')}）`,
  value: String(d.configKey)
})))
const currentConfigKeyDef = computed(() => configKeyDefs.value.find((d) => d.configKey === configForm.configKey))
const configScopeTypeOptions = computed(() => {
  const allowed = Array.isArray(currentConfigKeyDef.value?.scopeTypes)
    ? (currentConfigKeyDef.value?.scopeTypes as string[]).map(String)
    : []
  if (allowed.length === 0) return SCOPE_TYPE_OPTIONS
  return SCOPE_TYPE_OPTIONS.filter((o) => allowed.includes(o.value))
})
const configScopeKeyOptions = computed(() => withCurrentSystemOption(registeredSystemOptions.value, configForm.scopeKey))
const resolveSystemOptions = computed(() => withCurrentSystemOption(registeredSystemOptions.value, resolveForm.systemCode))
function onConfigScopeTypeChange(scopeType: string): void {
  if (scopeType === 'GLOBAL') {
    configForm.scopeKey = 'GLOBAL'
  } else if (scopeType === 'SYSTEM' && (!configForm.scopeKey || configForm.scopeKey === 'GLOBAL')) {
    configForm.scopeKey = ''
  }
}
function isEditableConfigItem(item?: Record<string, unknown>): boolean {
  if (!item) return false
  return configKeyDefs.value.some((d) => d.configKey === item.configKey && d.editableInConfigCenter === true)
}
function configOwnerLabel(configKey: string): string {
  return String(configKeyDefs.value.find((d) => d.configKey === configKey)?.ownerMenu || '对应专项菜单')
}
function applyConfigKeyDefaults(key: string, useDefaultValue: boolean): void {
  const def = configKeyDefs.value.find((d) => d.configKey === key && d.editableInConfigCenter === true)
  if (!def) return
  configForm.configKey = key
  configForm.valueType = String(def.valueType || 'STRING')
  configForm.secret = String(def.valueType) === 'SECRET'
  if (useDefaultValue) configForm.value = String(def.defaultValue ?? '')
  configForm.description = String(def.description || '')
  const allowed = Array.isArray(def.scopeTypes) ? (def.scopeTypes as string[]).map(String) : []
  if (allowed.length > 0 && !allowed.includes(String(configForm.scopeType))) {
    configForm.scopeType = allowed[0]
    if (configForm.scopeType === 'GLOBAL') configForm.scopeKey = 'GLOBAL'
  }
}
function onConfigKeyChange(key: string): void {
  if (configEditingId.value) return
  applyConfigKeyDefaults(key, true)
}
function resetConfigForm(): void {
  configEditingId.value = ''
  Object.assign(configForm, {
    scopeType: 'GLOBAL', scopeKey: 'GLOBAL', configKey: '', value: '', valueType: 'NUMBER', description: '', secret: false, enabled: true
  })
  const first = editableConfigKeyDefs.value[0]
  if (first) applyConfigKeyDefaults(String(first.configKey), true)
}
function openConfigDrawer(item?: Record<string, unknown>): void {
  if (item) {
    if (!isEditableConfigItem(item)) return
    configEditingId.value = String(item.id || '')
    Object.assign(configForm, {
      scopeType: String(item.scopeType || 'GLOBAL'), scopeKey: String(item.scopeKey || 'GLOBAL'),
      configKey: String(item.configKey || ''), value: String(item.value ?? ''), valueType: String(item.valueType || 'STRING'),
      description: String(item.description || ''), secret: !!item.secret, enabled: item.enabled !== false
    })
    const def = configKeyDefs.value.find((d) => d.configKey === configForm.configKey)
    if (def) {
      configForm.valueType = String(def.valueType || 'STRING')
      configForm.secret = String(def.valueType) === 'SECRET'
    }
  } else {
    resetConfigForm()
  }
  configDrawerOpen.value = true
}
function openResolveDrawer(): void {
  if (!resolveForm.key && allConfigKeyOptions.value.length > 0) {
    resolveForm.key = String(allConfigKeyOptions.value[0].value)
  }
  resolveDrawerOpen.value = true
}
async function loadConfigKeyDefs(): Promise<void> {
  try {
    const defs = await listConfigKeys()
    configKeyDefs.value = Array.isArray(defs) ? defs : []
  } catch (e) { fail(e) }
}
async function loadConfigItems(): Promise<void> {
  try {
    configItems.value = await listConfigItems({ scopeType: configFilter.scopeType, configKey: configFilter.configKey })
    configAudit.value = await listConfigAudit({ scopeType: configFilter.scopeType, configKey: configFilter.configKey, limit: 50 })
  } catch (e) { fail(e) }
}
async function onSaveConfig(): Promise<void> {
  try {
    if (!configForm.configKey) throw new Error('请选择系统支持的配置 Key')
    if (configForm.scopeType === 'SYSTEM' && !String(configForm.scopeKey || '').trim()) {
      throw new Error('请选择已注册系统作为作用域键')
    }
    if (!String(configForm.value ?? '').trim()) throw new Error('配置值不能为空')
    await saveConfigItem({ ...configForm })
    ok('配置项已保存（敏感值自动加密脱敏）')
    configDrawerOpen.value = false
    await loadConfigItems()
  } catch (e) { fail(e) }
}
async function onRollbackConfig(id: string): Promise<void> {
  try { await rollbackConfigItem(id); ok('配置项已回滚到上一版本'); await loadConfigItems() } catch (e) { fail(e) }
}
async function onDeleteConfig(id: string): Promise<void> {
  try { await deleteConfigItem(id); ok('配置项已删除'); await loadConfigItems() } catch (e) { fail(e) }
}
async function onResolveConfig(): Promise<void> {
  try {
    const r = await resolveConfig({ ...resolveForm })
    ok(`生效值：${JSON.stringify(r)}`)
  } catch (e) { fail(e) }
}
async function onRefreshConfigCache(): Promise<void> {
  try { const r = await refreshConfigCache(); ok(`配置缓存已刷新：${JSON.stringify(r)}`) } catch (e) { fail(e) }
}

// ---- Q-21 统一通知策略（待办 + 超时共用，PROCESS > SYSTEM > GLOBAL）----
const POLICY_SCOPE_TYPE_OPTIONS = [
  { label: '流程策略', value: 'PROCESS' },
  { label: '系统策略', value: 'SYSTEM' },
  { label: '全局默认', value: 'GLOBAL' }
]
const POLICY_SCOPE_ORDER: Record<string, number> = { PROCESS: 0, SYSTEM: 1, GLOBAL: 2 }
type NotifyTab = 'templates' | 'policies' | 'channels' | 'logs'
const NOTIFY_TABS: Array<{ value: NotifyTab; label: string }> = [
  { value: 'templates', label: '通知模板' },
  { value: 'policies', label: '通知策略' },
  { value: 'channels', label: '通知渠道' },
  { value: 'logs', label: '发送日志' }
]
const NOTIFY_TEMPLATE_TYPE_FILTER_OPTIONS = NOTIFY_TEMPLATE_TYPE_OPTIONS.map((item) => ({
  label: item.plainLabel,
  value: item.value
}))
const NOTIFY_LOG_STATUS_OPTIONS = [
  { label: '成功', value: 'SUCCESS' },
  { label: '失败', value: 'FAILED' },
  { label: '跳过', value: 'SKIPPED' }
]
const notifyTab = ref<NotifyTab>('templates')
const notifyTemplates = ref<Record<string, unknown>[]>([])
const notifyPolicy = ref<Record<string, unknown>>({})
const notifyPolicies = ref<Record<string, unknown>[]>([])
const notifyPolicyEditing = ref(false)
const notifyPreviewForm = reactive({ systemCode: '', processKey: '' })
const notifyTemplateFilter = reactive({ systemCode: '', templateCode: '', channel: '' })
const notifyLogFilter = reactive({ systemCode: '', templateCode: '', channel: '', status: '' })
const notifyLogs = ref<Record<string, unknown>[]>([])
const notifyChannelForm = reactive({
  emailHost: '', emailPort: '587', emailUsername: '', emailPassword: '', emailFrom: '',
  emailSslEnabled: false, emailStarttlsEnabled: true,
  dingtalkWebhook: '', dingtalkSecret: ''
})
const notifyChannelState = reactive({
  emailConfigured: false, emailPasswordConfigured: false,
  dingtalkConfigured: false, dingtalkSecretConfigured: false
})
const templateDrawerOpen = ref(false)
const notifyPolicyDrawerOpen = ref(false)
const notifyPreviewDrawerOpen = ref(false)
const notifyTestDrawerOpen = ref(false)
const templateForm = reactive<Record<string, any>>({
  systemCode: 'GLOBAL', templateCode: 'TODO_NOTIFY', name: '待办通知', channel: 'EMAIL', titleTemplate: '', contentTemplate: '', actionUrlTemplate: '', enabled: true
})
const notifyPolicyForm = reactive<Record<string, any>>({
  scopeType: 'PROCESS', scopeKey: '', channels: ['EMAIL', 'DINGTALK'], processUrl: '/task/todo?taskId=${taskId}', retryMax: '3', retryIntervalSeconds: '60'
})
const notifyTest = reactive({ systemCode: 'GLOBAL', templateCode: 'TODO_NOTIFY', channel: 'EMAIL', target: '' })
const templateSystemOptions = computed(() =>
  withCurrentSystemOption(globalRegisteredSystemOptions.value, templateForm.systemCode)
)
const processSelectOptions = computed(() =>
  processTemplates.value
    .map((p) => {
      const key = String(p.processKey || '')
      const name = String(p.processName || key)
      const systemName = String(p.systemName || '')
      return { label: `${name}（${key}）${systemName ? ` · ${systemName}` : ''}`, value: key }
    })
    .filter((option) => option.value)
)
function withCurrentProcessOption(
  options: Array<{ label: string; value: string; disabled?: boolean }>,
  current: unknown
): Array<{ label: string; value: string; disabled?: boolean }> {
  const value = String(current ?? '').trim()
  if (!value || options.some((o) => o.value === value)) return options
  return [...options, { label: `未登记流程（${value}）`, value, disabled: true }]
}
const notifyPolicyProcessOptions = computed(() =>
  withCurrentProcessOption(processSelectOptions.value, notifyPolicyForm.scopeKey)
)
const notifyPreviewProcessOptions = computed(() =>
  withCurrentProcessOption(processSelectOptions.value, notifyPreviewForm.processKey)
)
const notifyPolicySystemOptions = computed(() =>
  withCurrentSystemOption(registeredSystemOptions.value, notifyPolicyForm.scopeKey)
)
const notifyPolicyDrawerTitle = computed(() => (notifyPolicyEditing.value ? '编辑通知策略' : '新增通知策略'))
const notifyPolicyScopeKeyLabel = computed(() => {
  if (notifyPolicyForm.scopeType === 'PROCESS') return '流程'
  if (notifyPolicyForm.scopeType === 'SYSTEM') return '业务系统'
  return '作用域'
})
const notifyPolicyScopeHint = computed(() => {
  if (notifyPolicyForm.scopeType === 'PROCESS') return '按流程 Key 匹配，不细分到节点；相同流程 Key 对所有系统生效。'
  if (notifyPolicyForm.scopeType === 'SYSTEM') return '数据来自“系统注册”，按业务系统编码生效。'
  return '全局默认策略优先级最低，未命中流程/系统策略的通知都会使用它。'
})
function policyScopeLabel(scopeType: string): string {
  if (scopeType === 'PROCESS') return '流程策略'
  if (scopeType === 'SYSTEM') return '系统策略'
  if (scopeType === 'GLOBAL') return '全局默认'
  return scopeType || '-'
}
function policyScopeClass(scopeType: unknown): string {
  const normalized = String(scopeType || '').toUpperCase()
  if (normalized === 'PROCESS') return 'is-ok'
  if (normalized === 'SYSTEM') return 'is-info'
  return 'is-neutral'
}
const notifyTestSystemOptions = computed(() =>
  withCurrentSystemOption(globalRegisteredSystemOptions.value, notifyTest.systemCode)
)
const notifyTemplateSystemOptions = computed(() => globalRegisteredSystemOptions.value)
const notifyTemplateTypeFilterOptions = NOTIFY_TEMPLATE_TYPE_FILTER_OPTIONS
const filteredNotifyTemplates = computed(() =>
  notifyTemplates.value.filter((t) => {
    if (notifyTemplateFilter.systemCode && String(t.system_code || '') !== notifyTemplateFilter.systemCode) return false
    if (notifyTemplateFilter.templateCode && String(t.template_code || '') !== notifyTemplateFilter.templateCode) return false
    if (notifyTemplateFilter.channel && String(t.channel || '').toUpperCase() !== notifyTemplateFilter.channel) return false
    return true
  })
)
const filteredNotifyLogs = computed(() =>
  notifyLogs.value.filter((l) => {
    if (notifyLogFilter.systemCode && String(l.system_code || '') !== notifyLogFilter.systemCode) return false
    if (notifyLogFilter.templateCode && String(l.template_code || '') !== notifyLogFilter.templateCode) return false
    if (notifyLogFilter.channel && String(l.channel || '').toUpperCase() !== notifyLogFilter.channel) return false
    if (notifyLogFilter.status && String(l.status || '').toUpperCase() !== notifyLogFilter.status) return false
    return true
  })
)
const notifyLogSystemOptions = computed(() => {
  const map = new Map<string, string>()
  map.set('GLOBAL', '全局（GLOBAL）')
  categories.value.forEach((c) => {
    const code = String(c.sysCode || '')
    if (code) map.set(code, `${String(c.sysName || code)}（${code}）`)
  })
  notifyLogs.value.forEach((l) => {
    const code = String(l.system_code || '')
    if (code && !map.has(code)) map.set(code, code)
  })
  return Array.from(map.entries()).map(([value, label]) => ({ value, label }))
})
function notifyLogStatusLabel(status: string): string {
  const normalized = status.toUpperCase()
  if (normalized === 'SUCCESS') return '成功'
  if (normalized === 'FAILED') return '失败'
  if (normalized === 'SKIPPED') return '跳过'
  return status || '-'
}
function notifyLogStatusClass(status: unknown): string {
  const normalized = String(status || '').toUpperCase()
  if (normalized === 'SUCCESS') return 'is-ok'
  if (normalized === 'FAILED') return 'is-error'
  if (normalized === 'SKIPPED') return 'is-warn'
  return 'is-neutral'
}
const templateTypeOptions = computed(() => {
  const options: Array<{ label: string; value: string; disabled?: boolean }> = NOTIFY_TEMPLATE_TYPE_OPTIONS.map((item) => ({
    label: item.label,
    value: item.value
  }))
  const current = String(templateForm.templateCode || '')
  if (current && !options.some((item) => item.value === current)) {
    options.push({ label: `历史编码（${current}），请改选正式类型`, value: current, disabled: true })
  }
  return options
})
function notifyTemplateTypeLabel(code: string): string {
  return NOTIFY_TEMPLATE_TYPE_OPTIONS.find((item) => item.value === code)?.plainLabel || '历史编码'
}
function onTemplateTypeChange(code: string): void {
  templateForm.templateCode = code
  const option = NOTIFY_TEMPLATE_TYPE_OPTIONS.find((item) => item.value === code)
  if (!option) return
  const oldLabels = NOTIFY_TEMPLATE_TYPE_OPTIONS.map((item) => item.plainLabel)
  if (!templateForm.name || oldLabels.includes(String(templateForm.name))) {
    templateForm.name = option.plainLabel
  }
}
function openTemplateDrawer(t?: Record<string, unknown>): void {
  if (t) {
    Object.assign(templateForm, {
      systemCode: String(t.system_code || 'GLOBAL'), templateCode: String(t.template_code || ''),
      name: String(t.name || ''), channel: String(t.channel || 'EMAIL'), titleTemplate: String(t.title_template || ''),
      contentTemplate: String(t.content_template || ''), actionUrlTemplate: String(t.action_url_template || ''),
      enabled: t.enabled !== false && t.enabled !== 0
    })
  } else {
    Object.assign(templateForm, {
      systemCode: 'GLOBAL', templateCode: 'TODO_NOTIFY', name: '待办通知', channel: 'EMAIL', titleTemplate: '',
      contentTemplate: '', actionUrlTemplate: '', enabled: true
    })
  }
  templateDrawerOpen.value = true
}
function applyNotifyChannelSettings(settings: Record<string, unknown> | null | undefined): void {
  const email = (settings?.email || {}) as Record<string, any>
  const dingtalk = (settings?.dingtalk || {}) as Record<string, any>
  notifyChannelForm.emailHost = String(email.host || '')
  notifyChannelForm.emailPort = String(email.port ?? '587')
  notifyChannelForm.emailUsername = String(email.username || '')
  notifyChannelForm.emailPassword = ''
  notifyChannelForm.emailFrom = String(email.from || '')
  notifyChannelForm.emailSslEnabled = email.sslEnabled === true
  notifyChannelForm.emailStarttlsEnabled = email.starttlsEnabled !== false
  notifyChannelForm.dingtalkWebhook = String(dingtalk.webhook || '')
  notifyChannelForm.dingtalkSecret = ''
  notifyChannelState.emailConfigured = email.configured === true
  notifyChannelState.emailPasswordConfigured = email.passwordConfigured === true
  notifyChannelState.dingtalkConfigured = dingtalk.configured === true
  notifyChannelState.dingtalkSecretConfigured = dingtalk.secretConfigured === true
}
async function loadNotifyChannelSettings(): Promise<void> {
  try {
    applyNotifyChannelSettings(await getNotifyChannelSettings())
  } catch (e) { fail(e) }
}
async function onSaveNotifyChannelSettings(): Promise<void> {
  try {
    const email: Record<string, unknown> = {
      host: notifyChannelForm.emailHost.trim(),
      port: Number(notifyChannelForm.emailPort),
      username: notifyChannelForm.emailUsername.trim(),
      from: notifyChannelForm.emailFrom.trim(),
      sslEnabled: notifyChannelForm.emailSslEnabled,
      starttlsEnabled: notifyChannelForm.emailStarttlsEnabled
    }
    if (notifyChannelForm.emailPassword) email.password = notifyChannelForm.emailPassword
    const dingtalk: Record<string, unknown> = { webhook: notifyChannelForm.dingtalkWebhook.trim() }
    if (notifyChannelForm.dingtalkSecret) dingtalk.secret = notifyChannelForm.dingtalkSecret
    const saved = await saveNotifyChannelSettings({ email, dingtalk })
    applyNotifyChannelSettings(saved)
    ok('通知渠道配置已保存')
  } catch (e) { fail(e) }
}
function openNotifyTest(channel: 'EMAIL' | 'DINGTALK'): void {
  notifyTest.channel = channel
  notifyTest.target = channel === 'DINGTALK' ? '默认钉钉群' : ''
  notifyTestDrawerOpen.value = true
}
function openNotifyTestDrawer(): void {
  if (!notifyTest.channel) notifyTest.channel = 'EMAIL'
  if (!notifyTest.target && notifyTest.channel === 'DINGTALK') notifyTest.target = '默认钉钉群'
  notifyTestDrawerOpen.value = true
}
async function openNotifyPreviewDrawer(): Promise<void> {
  notifyPreviewDrawerOpen.value = true
  await loadNotifyPreview()
}
function onResetNotifyTemplateFilter(): void {
  Object.assign(notifyTemplateFilter, { systemCode: '', templateCode: '', channel: '' })
  notifyTemplatesPager.page = 1
}
async function onQueryNotifyTemplates(): Promise<void> {
  notifyTemplatesPager.page = 1
  await loadNotifyTemplateList()
}
function onResetNotifyLogFilter(): void {
  Object.assign(notifyLogFilter, { systemCode: '', templateCode: '', channel: '', status: '' })
  notifyLogsPager.page = 1
}
async function onQueryNotifyLogs(): Promise<void> {
  notifyLogsPager.page = 1
  await loadNotifyLogs()
}
function openNotifyPolicyDrawer(p?: Record<string, unknown>): void {
  notifyPolicyDrawerOpen.value = true
  if (p) {
    notifyPolicyEditing.value = true
    Object.assign(notifyPolicyForm, {
      scopeType: String(p.scopeType || 'PROCESS'),
      scopeKey: String(p.scopeKey || ''),
      channels: Array.isArray(p.channels) ? [...p.channels] : ['EMAIL', 'DINGTALK'],
      processUrl: String(p.processUrl ?? '/task/todo?taskId=${taskId}'),
      retryMax: String(p.retryMax ?? 3),
      retryIntervalSeconds: String(p.retryIntervalSeconds ?? 60)
    })
  } else {
    notifyPolicyEditing.value = false
    Object.assign(notifyPolicyForm, {
      scopeType: 'PROCESS',
      scopeKey: '',
      channels: ['EMAIL', 'DINGTALK'],
      processUrl: '/task/todo?taskId=${taskId}',
      retryMax: '3',
      retryIntervalSeconds: '60'
    })
  }
}
async function loadNotifyTemplateList(): Promise<void> {
  notifyTemplates.value = await listNotifyTemplates()
}
async function loadNotify(): Promise<void> {
  try {
    await loadNotifyChannelSettings()
    await loadNotifyTemplateList()
    await loadNotifyPolicies()
    await loadNotifyPreview()
    await loadNotifyLogs()
  } catch (e) { fail(e) }
}
async function onSaveTemplate(): Promise<void> {
  try {
    await saveNotifyTemplate({ ...templateForm })
    ok('通知模板已保存')
    templateDrawerOpen.value = false
    notifyTemplates.value = await listNotifyTemplates()
  } catch (e) { fail(e) }
}
async function loadNotifyPolicies(): Promise<void> {
  try {
    const rows = await listNotifyPolicies()
    notifyPolicies.value = [...rows].sort((a, b) => {
      const scopeA = String(a.scopeType || '')
      const scopeB = String(b.scopeType || '')
      const orderDiff = (POLICY_SCOPE_ORDER[scopeA] ?? 9) - (POLICY_SCOPE_ORDER[scopeB] ?? 9)
      if (orderDiff !== 0) return orderDiff
      return String(a.scopeKey || '').localeCompare(String(b.scopeKey || ''))
    })
  } catch (e) { fail(e) }
}
async function loadNotifyPreview(): Promise<void> {
  try {
    notifyPolicy.value = await getNotifyPolicy({
      systemCode: notifyPreviewForm.systemCode || undefined,
      processKey: notifyPreviewForm.processKey || undefined
    })
  } catch (e) { fail(e) }
}
function notifyScopeSource(field: string): string {
  const sources = notifyPolicy.value.sources
  if (!sources || typeof sources !== 'object') return ''
  const scope = String((sources as Record<string, unknown>)[field] || '')
  if (!scope) return ''
  const label = scope === 'PROCESS' ? '流程' : scope === 'SYSTEM' ? '系统' : scope === 'GLOBAL' ? '全局' : scope === 'DEFAULT' ? '默认值' : scope
  return `（来源：${label}）`
}
async function onSaveNotifyPolicy(): Promise<void> {
  try {
    const scopeType = String(notifyPolicyForm.scopeType || '')
    if (!scopeType) {
      fail(new Error('请选择策略类型'))
      return
    }
    const scopeKey = scopeType === 'GLOBAL' ? 'GLOBAL' : String(notifyPolicyForm.scopeKey || '').trim()
    if (!scopeKey) {
      fail(new Error(scopeType === 'PROCESS' ? '请选择流程' : '请选择业务系统'))
      return
    }
    await saveNotifyPolicy({
      scopeType, scopeKey,
      channels: Array.isArray(notifyPolicyForm.channels) ? notifyPolicyForm.channels : [],
      processUrl: notifyPolicyForm.processUrl,
      retryMax: Number(notifyPolicyForm.retryMax),
      retryIntervalSeconds: Number(notifyPolicyForm.retryIntervalSeconds)
    })
    ok('通知策略已保存')
    notifyPolicyDrawerOpen.value = false
    await loadNotifyPolicies()
    await loadNotifyPreview()
  } catch (e) { fail(e) }
}
async function onDeleteNotifyPolicy(p: Record<string, unknown>): Promise<void> {
  const scopeKey = String(p.scopeKey || '')
  if (typeof window !== 'undefined' && typeof window.confirm === 'function'
      && !window.confirm(`确认删除 ${scopeKey} 的通知策略？删除后将回退到上层策略。`)) {
    return
  }
  try {
    await deleteNotifyPolicy(String(p.scopeType), scopeKey)
    ok('通知策略已删除，已回退到上层策略')
    await loadNotifyPolicies()
    await loadNotifyPreview()
  } catch (e) { fail(e) }
}
async function onTestSend(): Promise<void> {
  try {
    const r = await testSendNotify({ ...notifyTest })
    ok(`测试发送结果：${r.status}（${r.errorMessage || r.error_message || ''}）`)
    notifyTestDrawerOpen.value = false
    await loadNotifyLogs()
  } catch (e) { fail(e) }
}
async function loadNotifyLogs(): Promise<void> {
  try { notifyLogs.value = await listNotifyLogs({ limit: 100 }) } catch (e) { fail(e) }
}
async function onRetryNotify(id: string): Promise<void> {
  try { const r = await retryNotifyLog(id); ok(`重试结果：${r.status}`); await loadNotifyLogs() } catch (e) { fail(e) }
}

// ---- Q-22 超时配置与工作日历 ----
const timeoutInnerTab = ref<'policy' | 'calendar'>('policy')
const timeoutPolicies = ref<Record<string, any>[]>([])
const timeoutFilters = reactive({ scopeType: '', systemCode: '', processKey: '' })
const timeoutDrawerOpen = ref(false)
const editingTimeoutPolicy = ref('')
const timeoutNodeOptions = ref<Array<{ label: string; value: string }>>([])
const timeoutNodesLoading = ref(false)
const timeoutPolicyForm = reactive<Record<string, any>>({})
const timeoutPreviewOpen = ref(false)
const timeoutPreview = reactive({ systemCode: '', processKey: '', nodeId: '' })
const timeoutPreviewData = ref<Record<string, any>>({})
const timeoutPreviewNodeOptions = ref<Array<{ label: string; value: string }>>([])

const timeoutProcessCatalog = computed(() => processTemplates.value.map((p) => {
  const sys = categories.value.find((c) => String(c.id) === String(p.systemId))
    || categories.value.find((c) => p.systemName && String(c.sysName) === String(p.systemName))
  const systemCode = String(p.systemCode || sys?.sysCode || '')
  return {
    processKey: String(p.processKey || ''),
    processName: String(p.processName || p.processKey || ''),
    systemCode,
    systemName: String(sys?.sysName || p.systemName || systemCode)
  }
}))
const timeoutFilterProcessOptions = computed(() =>
  timeoutProcessCatalog.value
    .filter((p) => !timeoutFilters.systemCode || p.systemCode === timeoutFilters.systemCode)
    .map((p) => ({ label: p.processName, value: p.processKey }))
)
const timeoutDrawerProcessOptions = computed(() =>
  timeoutProcessCatalog.value
    .filter((p) => !timeoutPolicyForm.systemCode || p.systemCode === timeoutPolicyForm.systemCode)
    .map((p) => ({ label: p.processName, value: p.processKey }))
)
const timeoutPreviewProcessOptions = computed(() =>
  timeoutProcessCatalog.value
    .filter((p) => !timeoutPreview.systemCode || p.systemCode === timeoutPreview.systemCode)
    .map((p) => ({ label: p.processName, value: p.processKey }))
)
const timeoutPolicySystemOptions = computed(() =>
  withCurrentSystemOption(registeredSystemOptions.value, timeoutPolicyForm.systemCode)
)

function emptyTimeoutPolicyForm(): Record<string, any> {
  return {
    scopeType: 'NODE', systemCode: '', processKey: '', nodeId: '', dueHours: '',
    remindEnabled: true, remindMaxCount: '3', remindIntervalMinutes: '60',
    escalateEnabled: false, escalateType: 'leader', escalateTarget: '', escalateLevel: '1',
    autoSkipEnabled: false
  }
}
function timeoutScopeLabel(scopeType: string): string {
  return ({ NODE: '节点策略', PROCESS: '流程策略', SYSTEM: '系统策略', GLOBAL: '全局默认' } as Record<string, string>)[scopeType] || scopeType
}
function timeoutScopeClass(scopeType: string): string {
  return `scope-${String(scopeType || '').toLowerCase()}`
}
function timeoutObjectMain(p: Record<string, any>): string {
  if (String(p.scopeType) === 'GLOBAL') return '全部业务系统'
  if (String(p.scopeType) === 'SYSTEM') return String(p.systemName || p.systemCode || '-')
  if (String(p.scopeType) === 'PROCESS') return String(p.processName || p.processKey || '-')
  return String(p.nodeName || p.nodeId || '-')
}
function timeoutObjectSub(p: Record<string, any>): string {
  if (String(p.scopeType) === 'GLOBAL') return '未单独配置的兜底策略'
  if (String(p.scopeType) === 'SYSTEM') return '业务系统'
  if (String(p.scopeType) === 'PROCESS') return `${p.systemName || p.systemCode || '-'} / 流程`
  return `${p.systemName || p.systemCode || '-'} / ${p.processName || p.processKey || '-'}`
}
function timeoutEscalateTargetText(p: Record<string, any>): string {
  if (String(p.escalateType) === 'user') return `指定人员 ${p.escalateTarget || '-'}`
  if (String(p.escalateType) === 'role') return `指定角色 ${p.escalateTarget || '-'}`
  return '当前处理人部门领导'
}
async function loadTimeoutPolicies(): Promise<void> {
  try {
    const params: Record<string, unknown> = {}
    if (timeoutFilters.scopeType) params.scopeType = timeoutFilters.scopeType
    if (timeoutFilters.systemCode) params.systemCode = timeoutFilters.systemCode
    if (timeoutFilters.processKey) params.processKey = timeoutFilters.processKey
    timeoutPolicies.value = await listTimeoutPolicies(params)
  } catch (e) { fail(e) }
}
function syncTimeoutFilterProcess(): void {
  if (!timeoutFilters.processKey) return
  const exists = timeoutFilterProcessOptions.value.some((p) => p.value === timeoutFilters.processKey)
  if (!exists) timeoutFilters.processKey = ''
}
function resetTimeoutFilters(): void {
  Object.assign(timeoutFilters, { scopeType: '', systemCode: '', processKey: '' })
  void loadTimeoutPolicies()
}
async function loadTimeoutNodes(processKey: string, target: 'drawer' | 'preview'): Promise<void> {
  if (!processKey) {
    if (target === 'drawer') timeoutNodeOptions.value = []
    else timeoutPreviewNodeOptions.value = []
    return
  }
  timeoutNodesLoading.value = true
  try {
    const nodes = await listTimeoutProcessNodes(processKey)
    const options = nodes.map((n) => ({ label: String(n.nodeName || n.nodeId || ''), value: String(n.nodeId || '') }))
    if (target === 'drawer') timeoutNodeOptions.value = options
    else timeoutPreviewNodeOptions.value = options
  } catch (e) {
    fail(e)
  } finally {
    timeoutNodesLoading.value = false
  }
}
async function openTimeoutDrawer(policy?: Record<string, any>): Promise<void> {
  editingTimeoutPolicy.value = policy ? String(policy.policyId || '') : ''
  Object.assign(timeoutPolicyForm, emptyTimeoutPolicyForm())
  if (policy) {
    Object.assign(timeoutPolicyForm, {
      scopeType: String(policy.scopeType || 'NODE'),
      systemCode: String(policy.scopeType) === 'GLOBAL' ? '' : String(policy.systemCode || ''),
      processKey: String(policy.processKey || ''),
      nodeId: String(policy.nodeId || ''),
      dueHours: String(policy.dueHours ?? ''),
      remindEnabled: !!policy.remindEnabled,
      remindMaxCount: String(policy.remindMaxCount ?? '0'),
      remindIntervalMinutes: String(policy.remindIntervalMinutes ?? '60'),
      escalateEnabled: !!policy.escalateEnabled,
      escalateType: String(policy.escalateType || 'leader'),
      escalateTarget: String(policy.escalateTarget || ''),
      escalateLevel: String(policy.escalateLevel ?? '1'),
      autoSkipEnabled: !!policy.autoSkipEnabled
    })
  }
  timeoutNodeOptions.value = []
  if (timeoutPolicyForm.scopeType === 'NODE' && timeoutPolicyForm.processKey) {
    await loadTimeoutNodes(String(timeoutPolicyForm.processKey), 'drawer')
  }
  timeoutDrawerOpen.value = true
}
function onTimeoutScopeTypeChange(value: string): void {
  if (value === 'GLOBAL') {
    timeoutPolicyForm.systemCode = ''
    timeoutPolicyForm.processKey = ''
    timeoutPolicyForm.nodeId = ''
    timeoutPolicyForm.autoSkipEnabled = false
  } else if (value === 'SYSTEM') {
    timeoutPolicyForm.processKey = ''
    timeoutPolicyForm.nodeId = ''
    timeoutPolicyForm.autoSkipEnabled = false
  } else if (value === 'PROCESS') {
    timeoutPolicyForm.nodeId = ''
    timeoutPolicyForm.autoSkipEnabled = false
  }
  timeoutNodeOptions.value = []
}
function onTimeoutSystemChange(): void {
  timeoutPolicyForm.processKey = ''
  timeoutPolicyForm.nodeId = ''
  timeoutNodeOptions.value = []
}
function onTimeoutProcessChange(value: string): void {
  timeoutPolicyForm.nodeId = ''
  timeoutNodeOptions.value = []
  if (timeoutPolicyForm.scopeType === 'NODE' && value) void loadTimeoutNodes(value, 'drawer')
}
async function onSaveTimeoutPolicy(): Promise<void> {
  const form = timeoutPolicyForm
  const scope = String(form.scopeType)
  if (scope !== 'GLOBAL' && !form.systemCode) { fail(new Error('请选择业务系统')); return }
  if ((scope === 'PROCESS' || scope === 'NODE') && !form.processKey) { fail(new Error('请选择流程模板')); return }
  if (scope === 'NODE' && !form.nodeId) { fail(new Error('请选择节点')); return }
  if (!editingTimeoutPolicy.value) {
    const duplicate = timeoutPolicies.value.some((p) =>
      String(p.scopeType) === scope &&
      String(p.systemCode || '') === (scope === 'GLOBAL' ? 'GLOBAL' : String(form.systemCode || '')) &&
      String(p.processKey || '') === ((scope === 'PROCESS' || scope === 'NODE') ? String(form.processKey || '') : '') &&
      String(p.nodeId || '') === (scope === 'NODE' ? String(form.nodeId || '') : '')
    )
    if (duplicate) { fail(new Error('该作用域对象已存在策略，请直接编辑')); return }
  }
  const payload: Record<string, unknown> = {
    scopeType: scope,
    systemCode: scope === 'GLOBAL' ? 'GLOBAL' : String(form.systemCode || ''),
    processKey: (scope === 'PROCESS' || scope === 'NODE') ? String(form.processKey || '') : '',
    nodeId: scope === 'NODE' ? String(form.nodeId || '') : '',
    dueHours: String(form.dueHours ?? '').trim(),
    remindEnabled: !!form.remindEnabled,
    remindMaxCount: String(form.remindMaxCount ?? '0').trim() || '0',
    remindIntervalMinutes: String(form.remindIntervalMinutes ?? '60').trim() || '60',
    escalateEnabled: !!form.escalateEnabled,
    escalateType: String(form.escalateType || 'leader'),
    escalateTarget: String(form.escalateTarget || '').trim(),
    escalateLevel: String(form.escalateLevel ?? '1').trim() || '1',
    autoSkipEnabled: scope === 'NODE' ? !!form.autoSkipEnabled : null
  }
  try {
    await saveTimeoutPolicy(payload)
    ok(editingTimeoutPolicy.value ? '超时策略已更新' : '超时策略已新增')
    timeoutDrawerOpen.value = false
    await loadTimeoutPolicies()
  } catch (e) { fail(e) }
}
async function onDeleteTimeoutPolicy(p: Record<string, any>): Promise<void> {
  if (!window.confirm(`确认删除“${timeoutScopeLabel(String(p.scopeType))}”吗？删除后该作用域将回退继承上层策略。`)) return
  try {
    await deleteTimeoutPolicy(String(p.scopeType), String(p.scopeKey))
    ok('已删除，回退继承上层策略')
    await loadTimeoutPolicies()
  } catch (e) { fail(e) }
}

// 生效预览
function timeoutSourceLabel(source: string): string {
  return ({ NODE: '节点策略', PROCESS: '流程策略', SYSTEM: '业务系统策略', GLOBAL: '全局默认', DEFAULT: '系统默认' } as Record<string, string>)[source] || source || '系统默认'
}
function timeoutSourceClass(source: string): string {
  return `source-${String(source || 'DEFAULT').toLowerCase()}`
}
function timeoutPreviewDisplayValue(row: { key: string; label: string }, value: unknown): string {
  if (row.key === 'dueHours') return String(value || '') ? `${value} 工作小时` : '未配置（不启用超时）'
  if (row.key === 'remindEnabled' || row.key === 'escalateEnabled' || row.key === 'autoSkipEnabled') return value ? '启用' : '停用'
  if (row.key === 'remindMaxCount') return Number(value) === 0 ? '不限次数' : `最多 ${value} 次`
  if (row.key === 'remindIntervalMinutes') return `${value ?? 60} 分钟`
  if (row.key === 'escalateType') {
    if (String(value) === 'user') return '指定人员'
    if (String(value) === 'role') return '指定角色'
    return '当前处理人的部门领导'
  }
  if (row.key === 'escalateTarget') return String(value || '') || '-'
  if (row.key === 'escalateLevel') return `向上 ${value ?? 1} 级`
  return String(value ?? '-')
}
const timeoutPreviewRows = computed(() => {
  const data = timeoutPreviewData.value || {}
  const sources = (data.sources || {}) as Record<string, string>
  return TIMEOUT_PREVIEW_FIELDS.map((row) => ({
    key: row.key,
    label: row.label,
    value: timeoutPreviewDisplayValue(row, data[row.key]),
    source: String(sources[row.key] || 'DEFAULT')
  }))
})
async function openTimeoutPreview(): Promise<void> {
  timeoutPreview.systemCode = categories.value.length ? String(categories.value[0].sysCode || '') : 'GLOBAL'
  timeoutPreview.processKey = ''
  timeoutPreview.nodeId = ''
  timeoutPreviewNodeOptions.value = []
  timeoutPreviewOpen.value = true
  await loadTimeoutPreview()
}
function onTimeoutPreviewSystemChange(): void {
  timeoutPreview.processKey = ''
  timeoutPreview.nodeId = ''
  timeoutPreviewNodeOptions.value = []
  void loadTimeoutPreview()
}
function onTimeoutPreviewProcessChange(value: string): void {
  timeoutPreview.nodeId = ''
  timeoutPreviewNodeOptions.value = []
  if (value) void loadTimeoutNodes(value, 'preview')
  void loadTimeoutPreview()
}
async function loadTimeoutPreview(): Promise<void> {
  try {
    timeoutPreviewData.value = await getTimeoutPolicy({
      systemCode: timeoutPreview.systemCode === 'GLOBAL' ? '' : timeoutPreview.systemCode,
      processKey: timeoutPreview.processKey,
      nodeId: timeoutPreview.nodeId
    })
  } catch (e) { fail(e) }
}

// 工作日历
const calendarConfig = ref<Record<string, unknown>>({})
const holidayForm = reactive({ source: 'MANUAL', apiUrl: '', year: String(new Date().getFullYear()) })
const calendarForm = reactive<Record<string, any>>({
  calendarCode: 'DEFAULT', scope: 'GLOBAL', name: '默认工作日历', version: 1,
  workdays: [1, 2, 3, 4, 5], morningStart: '09:00', morningEnd: '12:00',
  afternoonStart: '13:00', afternoonEnd: '18:00', holidays: [], extraWorkdays: []
})
const nowDate = new Date()
const calendarMonth = ref(`${nowDate.getFullYear()}-${String(nowDate.getMonth() + 1).padStart(2, '0')}`)
const selectedCalendarDate = ref('')
const newExceptionDate = ref('')
const newExceptionType = ref<'holiday' | 'makeup'>('holiday')
const todayDate = `${nowDate.getFullYear()}-${String(nowDate.getMonth() + 1).padStart(2, '0')}-${String(nowDate.getDate()).padStart(2, '0')}`

function pad2(n: number): string { return String(n).padStart(2, '0') }
function weekdayNumber(date: string): number {
  const d = new Date(`${date}T00:00:00`)
  const day = d.getDay()
  return day === 0 ? 7 : day
}
function dateWeekdayLabel(date: string): string {
  return `周${CALENDAR_WEEKDAY_LABELS[weekdayNumber(date) - 1] || ''}`
}
function minutesOf(time: string): number {
  const [h, m] = String(time || '0:0').split(':').map(Number)
  return (Number.isFinite(h) ? h : 0) * 60 + (Number.isFinite(m) ? m : 0)
}
const calendarDailyHours = computed(() => {
  const minutes = Math.max(0, minutesOf(calendarForm.morningEnd) - minutesOf(calendarForm.morningStart))
    + Math.max(0, minutesOf(calendarForm.afternoonEnd) - minutesOf(calendarForm.afternoonStart))
  const hours = minutes / 60
  return Number.isInteger(hours) ? String(hours) : hours.toFixed(1)
})
function dayTypeOf(date: string): 'work' | 'rest' | 'holiday' | 'makeup' {
  if ((calendarForm.holidays || []).includes(date)) return 'holiday'
  if ((calendarForm.extraWorkdays || []).includes(date)) return 'makeup'
  return (calendarForm.workdays || []).includes(weekdayNumber(date)) ? 'work' : 'rest'
}
const calendarCells = computed(() => {
  const [year, month] = String(calendarMonth.value || '').split('-').map(Number)
  if (!year || !month) return []
  const first = new Date(year, month - 1, 1)
  const firstWeekday = first.getDay() === 0 ? 7 : first.getDay()
  const total = new Date(year, month, 0).getDate()
  const cells: Array<{ date: string; day: number; type: string; label: string }> = []
  for (let i = 1; i < firstWeekday; i += 1) cells.push({ date: '', day: 0, type: '', label: '' })
  for (let d = 1; d <= total; d += 1) {
    const date = `${year}-${pad2(month)}-${pad2(d)}`
    const type = dayTypeOf(date)
    cells.push({
      date, day: d, type,
      label: type === 'holiday' ? '节假日' : type === 'makeup' ? '调休上班' : type === 'work' ? '工作' : '休息'
    })
  }
  return cells
})
const calendarMonthLabel = computed(() => {
  const [year, month] = String(calendarMonth.value || '').split('-')
  return `${year}年${Number(month)}月`
})
const calendarMonthWorkdays = computed(() => calendarCells.value.filter((c) => c.date && (c.type === 'work' || c.type === 'makeup')).length)
const calendarMonthHolidays = computed(() => calendarCells.value.filter((c) => c.date && c.type === 'holiday').length)
const calendarMonthMakeups = computed(() => calendarCells.value.filter((c) => c.date && c.type === 'makeup').length)
const calendarExceptions = computed(() => {
  const rows: Array<{ date: string; type: 'holiday' | 'makeup' }> = []
  for (const d of calendarForm.holidays || []) rows.push({ date: d, type: 'holiday' })
  for (const d of calendarForm.extraWorkdays || []) rows.push({ date: d, type: 'makeup' })
  return rows.sort((a, b) => a.date.localeCompare(b.date))
})
const selectedCalendarType = computed(() => {
  if (!selectedCalendarDate.value) return 'regular'
  if ((calendarForm.holidays || []).includes(selectedCalendarDate.value)) return 'holiday'
  if ((calendarForm.extraWorkdays || []).includes(selectedCalendarDate.value)) return 'makeup'
  return 'regular'
})
const selectedCalendarWeekday = computed(() => selectedCalendarDate.value ? dateWeekdayLabel(selectedCalendarDate.value) : '')
function changeCalendarMonth(delta: number): void {
  const [year, month] = String(calendarMonth.value).split('-').map(Number)
  const next = new Date(year, month - 1 + delta, 1)
  calendarMonth.value = `${next.getFullYear()}-${pad2(next.getMonth() + 1)}`
}
function setCalendarDayType(type: 'regular' | 'holiday' | 'makeup'): void {
  const date = selectedCalendarDate.value
  if (!date) return
  const holidays = new Set<string>(calendarForm.holidays || [])
  const extra = new Set<string>(calendarForm.extraWorkdays || [])
  holidays.delete(date)
  extra.delete(date)
  if (type === 'holiday') holidays.add(date)
  if (type === 'makeup') extra.add(date)
  calendarForm.holidays = Array.from(holidays).sort()
  calendarForm.extraWorkdays = Array.from(extra).sort()
}
function toggleCalendarWorkday(value: number): void {
  const set = new Set<number>(calendarForm.workdays || [])
  if (set.has(value)) set.delete(value)
  else set.add(value)
  calendarForm.workdays = Array.from(set).sort((a, b) => a - b)
}
function restoreRegularDefaults(): void {
  Object.assign(calendarForm, {
    workdays: [1, 2, 3, 4, 5], morningStart: '09:00', morningEnd: '12:00',
    afternoonStart: '13:00', afternoonEnd: '18:00'
  })
}
function restoreCalendarDefaults(): void {
  if (!window.confirm('确认恢复默认工作日历吗？将重置常规工作日、上下班时段以及全部节假日/调休设置。')) return
  Object.assign(calendarForm, {
    name: '默认工作日历', workdays: [1, 2, 3, 4, 5],
    morningStart: '09:00', morningEnd: '12:00', afternoonStart: '13:00', afternoonEnd: '18:00',
    holidays: [], extraWorkdays: []
  })
  holidayForm.source = 'MANUAL'
  holidayForm.apiUrl = ''
  selectedCalendarDate.value = ''
  ok('已恢复默认工作日历设置（尚未保存）')
}
function addCalendarException(): void {
  const date = String(newExceptionDate.value || '').trim()
  if (!date) { fail(new Error('请选择日期')); return }
  if (newExceptionType.value === 'holiday') {
    if (!(calendarForm.holidays || []).includes(date)) calendarForm.holidays = [...calendarForm.holidays, date].sort()
    calendarForm.extraWorkdays = (calendarForm.extraWorkdays || []).filter((d: string) => d !== date)
  } else {
    if (!(calendarForm.extraWorkdays || []).includes(date)) calendarForm.extraWorkdays = [...calendarForm.extraWorkdays, date].sort()
    calendarForm.holidays = (calendarForm.holidays || []).filter((d: string) => d !== date)
  }
  selectedCalendarDate.value = date
  calendarMonth.value = date.slice(0, 7)
  newExceptionDate.value = ''
}
function removeCalendarException(date: string): void {
  calendarForm.holidays = (calendarForm.holidays || []).filter((d: string) => d !== date)
  calendarForm.extraWorkdays = (calendarForm.extraWorkdays || []).filter((d: string) => d !== date)
  if (selectedCalendarDate.value === date) selectedCalendarDate.value = ''
}
function applyCalendarFromResponse(r: Record<string, unknown>): void {
  const calendar = r.calendar as Record<string, any> | undefined
  if (calendar) {
    Object.assign(calendarForm, {
      calendarCode: String(calendar.calendarCode || 'DEFAULT'),
      scope: String(calendar.scope || 'GLOBAL'),
      name: String(calendar.name || '默认工作日历'),
      version: Number(calendar.version || 1),
      workdays: String(calendar.workdays || '1,2,3,4,5').split(',').map((s) => Number(s.trim())).filter((n) => n >= 1 && n <= 7),
      morningStart: String(calendar.morningStart || '09:00'),
      morningEnd: String(calendar.morningEnd || '12:00'),
      afternoonStart: String(calendar.afternoonStart || '13:00'),
      afternoonEnd: String(calendar.afternoonEnd || '18:00'),
      holidays: Array.isArray(calendar.holidays) ? [...calendar.holidays] : [],
      extraWorkdays: Array.isArray(calendar.extraWorkdays) ? [...calendar.extraWorkdays] : []
    })
  }
  holidayForm.source = String(r.holidaySource || 'MANUAL')
  holidayForm.apiUrl = String(r.holidayApiUrl || '')
}
async function loadCalendarConfig(): Promise<void> {
  try {
    let r = await getCalendarConfig({ calendarCode: 'DEFAULT', scope: 'GLOBAL' })
    if (!r.calendar) {
      await ensureDefaultCalendar()
      r = await getCalendarConfig({ calendarCode: 'DEFAULT', scope: 'GLOBAL' })
    }
    calendarConfig.value = r
    applyCalendarFromResponse(r)
  } catch (e) { fail(e) }
}
async function onSaveCalendar(): Promise<void> {
  if (Number(calendarDailyHours.value) <= 0) { fail(new Error('每日工作时段合计必须大于 0')); return }
  try {
    await saveWorkCalendar({
      calendarCode: 'DEFAULT', scope: 'GLOBAL', name: calendarForm.name || '默认工作日历',
      workdays: (calendarForm.workdays || []).join(','),
      morningStart: calendarForm.morningStart, morningEnd: calendarForm.morningEnd,
      afternoonStart: calendarForm.afternoonStart, afternoonEnd: calendarForm.afternoonEnd,
      holidays: calendarForm.holidays || [], extraWorkdays: calendarForm.extraWorkdays || []
    })
    await saveHolidaySource({ systemCode: '', source: holidayForm.source, apiUrl: holidayForm.apiUrl })
    ok(`工作日历已保存，生成新版本`)
    await loadCalendarConfig()
  } catch (e) { fail(e) }
}
async function onSyncHolidays(): Promise<void> {
  try {
    if (holidayForm.source === 'API') {
      await saveHolidaySource({ systemCode: '', source: holidayForm.source, apiUrl: holidayForm.apiUrl })
    }
    const r = await syncHolidays({
      calendarCode: 'DEFAULT', scope: 'GLOBAL', systemCode: '', source: holidayForm.source,
      year: holidayForm.year, holidays: calendarForm.holidays || [], extraWorkdays: calendarForm.extraWorkdays || []
    })
    ok(`节假日同步完成（${r.source}）`)
    await loadCalendarConfig()
  } catch (e) { fail(e) }
}

// ---- Q-23 统一待办 ----
const todoDrawerOpen = ref(false)
const todoForm = reactive<Record<string, any>>({
  systemCode: '', pushUrl: '', completeUrl: '', authType: 'NONE', authToken: '', timeoutMs: '3000', maxRetry: '5', enabled: true
})
const todoSystemOptions = computed(() => withCurrentSystemOption(registeredSystemOptions.value, todoForm.systemCode))
const todoMonitor = ref<Record<string, unknown>>({})
const todoEvents = ref<Record<string, unknown>[]>([])
async function loadTodo(): Promise<void> {
  try {
    const cfg = await getTodoConfig({ systemCode: todoForm.systemCode })
    Object.assign(todoForm, {
      pushUrl: cfg.pushUrl || '', completeUrl: cfg.completeUrl || '', authType: cfg.authType || 'NONE',
      timeoutMs: String(cfg.timeoutMs ?? 3000), maxRetry: String(cfg.maxRetry ?? 5), enabled: !!cfg.enabled
    })
    await loadTodoMonitor()
    todoEvents.value = await listTodoEvents({ systemCode: String(todoForm.systemCode || ''), limit: 50 })
  } catch (e) { fail(e) }
}
async function loadTodoMonitor(): Promise<void> {
  try { todoMonitor.value = await getTodoMonitor({ systemCode: todoForm.systemCode }) } catch (e) { fail(e) }
}
async function onSaveTodoConfig(): Promise<void> {
  try {
    await saveTodoConfig({ ...todoForm, timeoutMs: Number(todoForm.timeoutMs || 3000), maxRetry: Number(todoForm.maxRetry || 5) })
    ok('待办推送配置已保存（已同步维护 TASK_CREATED / TASK_COMPLETED 订阅）')
    todoDrawerOpen.value = false
    await loadTodo()
  } catch (e) { fail(e) }
}
async function onTestPushTodo(): Promise<void> {
  try {
    const r = await testPushTodo({ systemCode: todoForm.systemCode || 'GLOBAL', taskId: `T-TEST-${Date.now()}`, assignee: 'test-user' })
    ok(`测试事件已发布并分发：${JSON.stringify(r.dispatch)}`)
    await loadTodo()
  } catch (e) { fail(e) }
}
async function onDispatchTodo(): Promise<void> {
  try { const r = await dispatchTodo(); ok(`Outbox 分发完成：${JSON.stringify(r)}`); await loadTodo() } catch (e) { fail(e) }
}

// ---- Q-24 人员组织接口 ----
const identityCatalog = ref<Record<string, unknown>[]>([])
const identities = ref<Record<string, unknown>[]>([])
const identityOptions = ref<{ label: string; value: string }[]>([])
const identityDrawerOpen = ref(false)
const mockBase = `${window.location.origin}/mock/identity`
const defaultIdentityForm = (): Record<string, any> => ({
  systemCode: 'GLOBAL', interfaceCode: 'USER_LOOKUP', name: '', baseUrl: mockBase, path: '/users/{userId}',
  httpMethod: 'GET', authType: 'NONE', authUsername: '', authSecret: '',
  connectTimeoutMs: '3000', readTimeoutMs: '5000', cacheTtlSeconds: '60', fieldMappingJson: '', enabled: true
})
const identityForm = reactive<Record<string, any>>(defaultIdentityForm())
const identitySystemOptions = computed(() =>
  withCurrentSystemOption(globalRegisteredSystemOptions.value, identityForm.systemCode)
)
function openIdentityDrawer(item?: Record<string, unknown>): void {
  if (item) {
    Object.assign(identityForm, {
      systemCode: String(item.systemCode || 'GLOBAL'), interfaceCode: String(item.interfaceCode || 'USER_LOOKUP'),
      name: String(item.name || ''), baseUrl: String(item.baseUrl || mockBase), path: String(item.path || ''),
      httpMethod: String(item.httpMethod || 'GET'), authType: String(item.authType || 'NONE'),
      authUsername: String(item.authUsername || ''), authSecret: '',
      connectTimeoutMs: String(item.connectTimeoutMs ?? 3000), readTimeoutMs: String(item.readTimeoutMs ?? 5000),
      cacheTtlSeconds: String(item.cacheTtlSeconds ?? 60), fieldMappingJson: String(item.fieldMappingJson || ''),
      enabled: item.enabled !== false && item.enabled !== 0
    })
  } else {
    Object.assign(identityForm, defaultIdentityForm())
  }
  identityDrawerOpen.value = true
}
async function loadIdentities(): Promise<void> {
  try {
    if (identityCatalog.value.length === 0) {
      identityCatalog.value = await listIdentityCatalog()
      identityOptions.value = identityCatalog.value.map((c) => ({ label: `${c.interfaceCode} - ${c.name}`, value: String(c.interfaceCode) }))
    }
    identities.value = await listIdentityInterfaces({})
  } catch (e) { fail(e) }
}
async function onSaveIdentity(): Promise<void> {
  try {
    await saveIdentityInterface({ ...identityForm })
    ok('人员组织接口配置已保存')
    identityDrawerOpen.value = false
    await loadIdentities()
  } catch (e) { fail(e) }
}
async function onTestIdentity(): Promise<void> {
  try {
    const r = await testIdentityInterface({ ...identityForm, sampleId: '1001' })
    ok(`连通测试：${r.success ? '成功' : '失败'} HTTP ${r.statusCode || '-'}，耗时 ${r.durationMs}ms`)
  } catch (e) { fail(e) }
}
async function onDeleteIdentity(id: string): Promise<void> {
  try { await deleteIdentityInterface(id); ok('接口配置已删除'); await loadIdentities() } catch (e) { fail(e) }
}

// ---- Q-25 待办代理 ----
const agentDrawerOpen = ref(false)
const agentForm = reactive<Record<string, any>>({
  scopeType: 'GLOBAL', scopeKey: 'GLOBAL', systemCode: '', processKey: '', endpoint: '', authType: 'NONE',
  authToken: '', timeoutMs: '3000', cacheTtlSeconds: '60', fallback: 'KEEP_ASSIGNEE', enabled: false
})
const agentScopeKeyOptions = computed(() => withCurrentSystemOption(registeredSystemOptions.value, agentForm.scopeKey))
const agentSystemOptions = computed(() => withCurrentSystemOption(registeredSystemOptions.value, agentForm.systemCode))
function onAgentScopeTypeChange(scopeType: string): void {
  if (scopeType === 'GLOBAL') {
    agentForm.scopeKey = 'GLOBAL'
    agentForm.systemCode = ''
    agentForm.processKey = ''
  } else if (scopeType === 'SYSTEM') {
    if (!agentForm.scopeKey || agentForm.scopeKey === 'GLOBAL') agentForm.scopeKey = ''
    agentForm.systemCode = agentForm.scopeKey || ''
    agentForm.processKey = ''
  } else if (scopeType === 'PROCESS') {
    agentForm.scopeKey = agentForm.processKey || ''
  }
}
function onAgentScopeKeyChange(code: string): void {
  agentForm.scopeKey = code || ''
  agentForm.systemCode = code || ''
}
function onAgentSystemCodeChange(code: string): void {
  if (agentForm.scopeType === 'SYSTEM') agentForm.scopeKey = code || ''
}
const agentAudit = ref<Record<string, unknown>[]>([])
async function loadAgent(): Promise<void> {
  try {
    const cfg = await getAgentConfig({ systemCode: agentForm.systemCode, processKey: agentForm.processKey })
    Object.assign(agentForm, {
      endpoint: cfg.endpoint || '', authType: cfg.authType || 'NONE', timeoutMs: String(cfg.timeoutMs ?? 3000),
      cacheTtlSeconds: String(cfg.cacheTtlSeconds ?? 60), fallback: cfg.fallback || 'KEEP_ASSIGNEE', enabled: !!cfg.enabled
    })
    await loadAgentAudit()
  } catch (e) { fail(e) }
}
async function onSaveAgentConfig(): Promise<void> {
  try {
    if (agentForm.scopeType === 'SYSTEM') {
      if (!agentForm.scopeKey) throw new Error('请选择已注册系统作为作用域键')
      agentForm.systemCode = agentForm.scopeKey
    } else if (agentForm.scopeType === 'GLOBAL') {
      agentForm.scopeKey = 'GLOBAL'
      agentForm.systemCode = ''
      agentForm.processKey = ''
    } else if (agentForm.scopeType === 'PROCESS') {
      if (!agentForm.processKey) throw new Error('流程作用域请填写流程 Key')
      agentForm.scopeKey = agentForm.processKey
    }
    await saveAgentConfig({ ...agentForm, timeoutMs: Number(agentForm.timeoutMs || 3000), cacheTtlSeconds: Number(agentForm.cacheTtlSeconds || 60) })
    ok('待办代理配置已保存')
    agentDrawerOpen.value = false
    await loadAgent()
  } catch (e) { fail(e) }
}
async function onTestAgent(): Promise<void> {
  try {
    const r = await testAgentConfig({ systemCode: agentForm.systemCode, processKey: agentForm.processKey, assignee: 'test-user' })
    ok(`代理接口测试：${r.success ? '成功' : '失败'}，代理列表 ${JSON.stringify(r.agents)}${r.error ? '，错误：' + r.error : ''}`)
    await loadAgentAudit()
  } catch (e) { fail(e) }
}
async function onQueryAgent(): Promise<void> {
  try {
    const r = await queryAgent({ systemCode: agentForm.systemCode, processKey: agentForm.processKey, taskId: 'T-DEMO', assignee: 'zhangsan' })
    ok(`代理查询：来源 ${r.source}，结果 ${JSON.stringify(r.agents)}，降级=${r.fallback}`)
    await loadAgentAudit()
  } catch (e) { fail(e) }
}
async function loadAgentAudit(): Promise<void> {
  try { agentAudit.value = await listAgentAudit({ systemCode: agentForm.systemCode, limit: 50 }) } catch (e) { fail(e) }
}

// 各列表客户端分页
const categoriesPager = usePager(categories)
const systemsPager = usePager(systems)
const tokensPager = usePager(tokens)
const configItemsPager = usePager(configItems)
const configAuditPager = usePager(configAudit)
const notifyTemplatesPager = usePager(filteredNotifyTemplates)
const notifyPoliciesPager = usePager(notifyPolicies)
const notifyLogsPager = usePager(filteredNotifyLogs)
const todoEventsPager = usePager(todoEvents)
const identitiesPager = usePager(identities)
const agentAuditPager = usePager(agentAudit)

async function loadTab(): Promise<void> {
  feedback.value = ''
  if (props.tab === 'system-categories') {
    await loadCategories()
    return
  }
  // 系统注册是所有系统级配置与系统接入的统一数据源
  await loadCategories()
  switch (props.tab) {
    case 'systems': await loadSystems(); break
    case 'config': await loadConfigKeyDefs(); await loadConfigItems(); break
    case 'notify': await loadNotify(); break
    case 'timeout':
      // 超时策略的业务系统/流程模板/节点都来自数据库，进入本页需先取到流程模板选项
      await loadProcessTemplates()
      await Promise.all([loadTimeoutPolicies(), loadCalendarConfig()])
      break
    case 'todo': await loadTodo(); break
    case 'identity': await loadIdentities(); break
    case 'agent': await loadAgent(); break
  }
}

// 二级菜单间切换时组件实例会被复用，监听 tab 变化按需加载当前模块
watch(() => props.tab, () => { void loadTab() }, { immediate: true })
</script>

<style scoped>
.system-config-page { padding: 16px; }
.feedback { margin-bottom: 12px; padding: 8px 12px; border-radius: 6px; background: #f0f7ff; color: #1d4f91; word-break: break-all; }
.toolbar { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; margin: 10px 0; }
.filter-bar { display: flex; flex-wrap: wrap; align-items: flex-end; gap: 10px; margin-bottom: 10px; }
.filter-bar :deep(.n-form-item) { margin-bottom: 0; }
.filter-bar :deep(.n-select) { width: 160px; }
.filter-bar :deep(.n-input) { width: 200px; }
.filter-bar--config { flex-wrap: nowrap; align-items: center; gap: 12px; padding: 12px 14px; border: 1px solid #e5e7eb; border-radius: 8px; background: #fafbfc; }
.filter-bar--config :deep(.n-form-item) { flex: 0 0 auto; margin-bottom: 0; }
.filter-bar--config :deep(.n-form-item-label) { white-space: nowrap; }
.filter-bar--config :deep(.n-select) { width: 150px; }
.filter-bar--config .filter-key-item { flex: 1 1 240px; min-width: 200px; }
.filter-bar--config .filter-key-item :deep(.n-input) { width: 100%; }
.filter-actions { display: flex; flex-wrap: nowrap; align-items: center; gap: 8px; flex-shrink: 0; margin-left: auto; }
.table-scroll { width: 100%; overflow-x: auto; }
.data-table { width: 100%; min-width: 640px; border-collapse: collapse; margin: 10px 0; font-size: 12px; }
.data-table th, .data-table td { border: 1px solid #e5e7eb; padding: 6px 8px; text-align: left; vertical-align: top; }
.data-table th { background: #f7f8fa; font-weight: 600; }
/* 操作列吸附在右侧，表格横向滚动时无需拖到最右才能操作 */
.data-table thead th:last-child,
.data-table tbody td:last-child { position: sticky; right: 0; z-index: 2; background: #fff; box-shadow: -6px 0 6px -6px rgba(15, 23, 42, 0.18); }
.data-table thead th:last-child { background: #f7f8fa; z-index: 3; }
.data-table--no-sticky thead th:last-child,
.data-table--no-sticky tbody td:last-child { position: static; box-shadow: none; }
.mono { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; word-break: break-all; }
.hint { margin-top: 8px; color: #666; font-size: 12px; line-height: 1.6; }
.empty { padding: 20px 0; text-align: center; color: #888; font-size: 13px; }
.pager { display: flex; justify-content: flex-end; margin-top: 10px; }
.channel-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(360px, 1fr)); gap: 14px; margin: 10px 0 12px; }
.channel-section { border: 1px solid #e5e7eb; border-radius: 8px; padding: 12px 14px; background: #fafbfc; min-width: 0; }
.channel-title { display: flex; align-items: center; justify-content: space-between; gap: 8px; margin-bottom: 10px; font-weight: 600; }
.channel-form-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 0 12px; }
.channel-field { display: flex; flex-direction: column; gap: 4px; margin-bottom: 10px; min-width: 0; }
.channel-field--full { grid-column: 1 / -1; }
.channel-label { font-size: 12px; color: #4b5563; }
.channel-switch-row { display: flex; flex-wrap: wrap; gap: 8px 18px; margin-bottom: 8px; }
.channel-switch { display: flex; align-items: center; gap: 6px; }
.channel-actions { display: flex; justify-content: flex-end; margin-top: 8px; }
.status-tag { font-size: 12px; font-weight: 400; padding: 1px 8px; border-radius: 10px; background: #fef3c7; color: #92400e; white-space: nowrap; }
.status-tag.is-ok { background: #dcfce7; color: #166534; }
.summary-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(240px, 1fr)); gap: 8px 16px; padding: 8px 0; font-size: 13px; }
.summary-grid > div { display: flex; gap: 8px; align-items: flex-start; min-width: 0; }
.summary-label { color: #888; flex-shrink: 0; }
.summary-line { padding: 4px 0; font-size: 13px; line-height: 1.6; }
.drawer-form :deep(.n-form-item) { margin-bottom: 14px; }
.drawer-form :deep(.n-form-item-blank) { display: block; }
.drawer-form :deep(.n-select) { width: 100%; }
.field-hint { margin-top: 6px; color: #888; font-size: 12px; line-height: 1.5; }
.drawer-section-title { margin: 16px 0 8px; font-size: 14px; font-weight: 600; }
.example-endpoint { padding: 8px 10px; border-radius: 6px; background: #f0f7ff; color: #1d4f91; font-size: 13px; word-break: break-all; }
.code-sample { margin: 0; padding: 10px 12px; border-radius: 6px; background: #f6f8fa; color: #24292f; font-family: ui-monospace, SFMono-Regular, Menlo, monospace; font-size: 12px; line-height: 1.55; white-space: pre-wrap; word-break: break-all; }
.text-danger { color: #d03050; font-weight: 600; }
.policy-tabs { display: flex; flex-wrap: wrap; gap: 8px; margin: 12px 0; }
.policy-tab { display: flex; flex-direction: column; align-items: flex-start; gap: 2px; padding: 8px 14px; border: 1px solid #d9d9d9; border-radius: 8px; background: #fff; color: #333; cursor: pointer; text-align: left; transition: all .15s ease; }
.policy-tab small { color: #888; font-size: 11px; }
.policy-tab:hover { border-color: #18a058; }
.policy-tab.active { border-color: #18a058; background: #f0faf4; color: #166534; box-shadow: 0 0 0 1px rgba(24, 160, 88, .15); }
.policy-tab.active small { color: #4b7a5e; }
.notify-page { display: flex; flex-direction: column; gap: 12px; }
.notify-main-tabs { display: flex; flex-wrap: wrap; gap: 4px; padding: 0 6px; border-bottom: 1px solid #e5e7eb; background: #fff; border-radius: 8px 8px 0 0; }
.notify-main-tab { position: relative; padding: 10px 20px; border: none; background: transparent; color: #4b5563; font-size: 14px; cursor: pointer; transition: color .15s ease; }
.notify-main-tab:hover { color: #18a058; }
.notify-main-tab.active { color: #18a058; font-weight: 600; }
.notify-main-tab.active::after { content: ''; position: absolute; left: 16px; right: 16px; bottom: -1px; height: 2px; border-radius: 2px; background: #18a058; }
.notify-tab-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; margin-bottom: 10px; }
.notify-tab-title { font-size: 15px; font-weight: 600; color: #1f2937; }
.notify-tab-actions { display: flex; flex-wrap: nowrap; align-items: center; gap: 8px; flex-shrink: 0; }
.notify-status-strip { display: flex; flex-wrap: wrap; gap: 10px 24px; padding: 10px 12px; margin: 10px 0 12px; border: 1px solid #e5e7eb; border-radius: 8px; background: #fafbfc; font-size: 13px; }
.notify-status-strip > div { display: flex; align-items: center; gap: 8px; }
.notify-page .filter-bar--config { flex-wrap: wrap; row-gap: 10px; }
.channel-tags { display: inline-flex; flex-wrap: wrap; gap: 4px; }
.cell-main { color: #1f2937; line-height: 1.5; }
.cell-sub { margin-top: 2px; color: #888; font-size: 12px; line-height: 1.45; display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; }
.cell-error { color: #b45309; font-size: 12px; line-height: 1.5; word-break: break-word; }
.status-tag.is-neutral { background: #eef2f7; color: #475569; }
.status-tag.is-info { background: #dbeafe; color: #1d4ed8; }
.status-tag.is-warn { background: #fef3c7; color: #92400e; }
.status-tag.is-error { background: #fee2e2; color: #b91c1c; }

/* ---- 超时配置 ---- */
.timeout-priority-hint { margin-bottom: 10px; }
.timeout-filter-bar { display: flex; flex-wrap: wrap; align-items: flex-end; gap: 10px 14px; padding: 12px 14px; margin-bottom: 4px; border: 1px solid #e5e7eb; border-radius: 8px; background: #fafbfc; }
.timeout-filter-item { display: flex; flex-direction: column; gap: 4px; min-width: 150px; }
.timeout-filter-item--wide { flex: 1 1 240px; min-width: 220px; }
.timeout-filter-item > span { font-size: 12px; color: #4b5563; }
.timeout-filter-item :deep(.n-select), .timeout-filter-item :deep(.n-input) { width: 100%; }
.timeout-filter-actions { margin-left: auto; }
.timeout-policy-table { min-width: 1080px; }
.timeout-policy-table tbody tr:hover { background: #f8fafc; }
.timeout-scope-pill { display: inline-block; padding: 2px 10px; border-radius: 10px; font-size: 12px; font-weight: 600; white-space: nowrap; }
.timeout-scope-pill.scope-node { background: #dcfce7; color: #166534; }
.timeout-scope-pill.scope-process { background: #dbeafe; color: #1d4ed8; }
.timeout-scope-pill.scope-system { background: #ede9fe; color: #6d28d9; }
.timeout-scope-pill.scope-global { background: #f1f5f9; color: #475569; }
.timeout-muted { color: #9ca3af; font-size: 12px; }
.timeout-tag { display: inline-block; padding: 1px 8px; border-radius: 10px; font-size: 12px; white-space: nowrap; background: #e2e8f0; color: #334155; }
.timeout-tag.on { background: #dcfce7; color: #166534; }
.timeout-tag.off { background: #eef2f7; color: #64748b; }
.timeout-tag.severe { background: #fee2e2; color: #b91c1c; font-weight: 600; }
.timeout-tag.holiday { background: #fee2e2; color: #b91c1c; }
.timeout-tag.makeup { background: #dbeafe; color: #1d4ed8; }
.timeout-policy-table td .cell-main { font-weight: 600; }
.timeout-policy-table .cell-actions { white-space: nowrap; }
.timeout-policy-table .cell-actions .n-button + .n-button { margin-left: 6px; }
.timeout-policy-footer { padding: 6px 2px; color: #6b7280; font-size: 12px; }
.timeout-callout { margin: 8px 0; padding: 8px 12px; border: 1px solid #dbeafe; border-radius: 6px; background: #f0f7ff; color: #1e40af; font-size: 13px; line-height: 1.6; }
.timeout-danger-callout { margin-top: 8px; padding: 8px 12px; border: 1px solid #fecaca; border-radius: 6px; background: #fef2f2; color: #b91c1c; font-size: 12px; line-height: 1.6; }
.timeout-form-row { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
.timeout-switch-row { display: flex; flex-wrap: wrap; gap: 12px 24px; margin: 4px 0 12px; }
.timeout-section-title { display: flex; align-items: center; gap: 8px; margin-top: 18px; padding-top: 14px; border-top: 1px dashed #e5e7eb; }
.timeout-section-hint { margin: -2px 0 10px; }
.timeout-form-disabled { opacity: .55; }
.timeout-preview-table { min-width: 520px; }
.timeout-source-pill, .timeout-preview-table .timeout-tag.source-node { background: #dcfce7; color: #166534; }
.timeout-preview-table .timeout-tag.source-process { background: #dbeafe; color: #1d4ed8; }
.timeout-preview-table .timeout-tag.source-system { background: #ede9fe; color: #6d28d9; }
.timeout-preview-table .timeout-tag.source-global { background: #f1f5f9; color: #475569; }
.timeout-preview-table .timeout-tag.source-default { background: #fef3c7; color: #92400e; }

/* ---- 工作日历 ---- */
.timeout-calendar-hint { margin-bottom: 10px; }
.cal-topbar { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 12px 20px; padding: 12px 16px; margin-bottom: 12px; border: 1px solid #e5e7eb; border-radius: 10px; background: #fff; }
.cal-identity { display: flex; align-items: center; gap: 10px; min-width: 0; }
.cal-name { font-size: 16px; font-weight: 700; color: #1f2937; }
.cal-meta { color: #6b7280; font-size: 12px; white-space: nowrap; }
.cal-stats { display: flex; flex-wrap: wrap; gap: 8px; }
.cal-stat { display: flex; flex-direction: column; gap: 2px; padding: 6px 14px; border: 1px solid #e5e7eb; border-radius: 8px; background: #fafbfc; min-width: 112px; }
.cal-stat span { color: #6b7280; font-size: 11px; }
.cal-stat strong { color: #1f2937; font-size: 14px; white-space: nowrap; }
.cal-layout { display: grid; grid-template-columns: minmax(0, 1.35fr) minmax(300px, .85fr); gap: 14px; align-items: start; }
.cal-side { display: flex; flex-direction: column; gap: 14px; min-width: 0; }
.cal-panel { border: 1px solid #e5e7eb; border-radius: 10px; background: #fff; padding: 14px 16px; min-width: 0; }
.cal-panel-head { display: flex; align-items: center; justify-content: space-between; gap: 10px; margin-bottom: 12px; }
.cal-panel-title { margin: 0; font-size: 14px; font-weight: 700; color: #1f2937; }
.cal-side-tip { color: #9ca3af; font-size: 12px; }
.cal-month-nav { display: flex; align-items: center; gap: 8px; }
.cal-nav-btn { width: 28px; height: 28px; border: 1px solid #d1d5db; border-radius: 6px; background: #fff; color: #374151; font-size: 18px; line-height: 1; cursor: pointer; }
.cal-nav-btn:hover { border-color: #18a058; color: #18a058; }
.cal-month-label { min-width: 92px; text-align: center; font-size: 14px; font-weight: 600; color: #1f2937; }
.cal-weekdays { display: grid; grid-template-columns: repeat(7, minmax(0, 1fr)); gap: 6px; margin-bottom: 6px; }
.cal-weekday { padding: 4px 0; text-align: center; color: #6b7280; font-size: 12px; font-weight: 600; }
.cal-weekday.weekend { color: #d97706; }
.cal-grid { display: grid; grid-template-columns: repeat(7, minmax(0, 1fr)); gap: 6px; }
.cal-cell { position: relative; display: flex; flex-direction: column; align-items: flex-start; justify-content: space-between; min-height: 66px; padding: 6px 8px; border: 1px solid #e5e7eb; border-radius: 8px; background: #fff; cursor: pointer; transition: box-shadow .15s ease, border-color .15s ease; }
.cal-cell:hover { border-color: #60a5fa; box-shadow: 0 1px 4px rgba(37, 99, 235, .12); }
.cal-cell--blank { border: none; background: transparent; cursor: default; min-height: 66px; }
.cal-cell--blank:hover { box-shadow: none; }
.cal-cell--work { background: #f8fafc; }
.cal-cell--rest { background: #f3f4f6; color: #6b7280; }
.cal-cell--holiday { background: #fef2f2; border-color: #fecaca; }
.cal-cell--makeup { background: #eff6ff; border-color: #bfdbfe; }
.cal-cell.selected { border: 2px solid #2563eb; box-shadow: 0 0 0 2px rgba(37, 99, 235, .12); }
.cal-cell.today .cal-day { display: inline-flex; align-items: center; justify-content: center; min-width: 22px; height: 22px; border-radius: 50%; background: #18a058; color: #fff; }
.cal-day { font-size: 14px; font-weight: 600; line-height: 1.2; }
.cal-tag { font-size: 10px; line-height: 1.2; white-space: nowrap; color: #9ca3af; }
.cal-cell--work .cal-tag { color: #64748b; }
.cal-cell--rest .cal-tag { color: #9ca3af; }
.cal-cell--holiday .cal-tag { color: #b91c1c; font-weight: 600; }
.cal-cell--makeup .cal-tag { color: #1d4ed8; font-weight: 600; }
.cal-legend { display: flex; flex-wrap: wrap; align-items: center; gap: 8px 16px; margin-top: 12px; padding-top: 10px; border-top: 1px dashed #e5e7eb; font-size: 12px; color: #6b7280; }
.cal-legend-item { display: inline-flex; align-items: center; gap: 5px; }
.cal-legend-dot { width: 10px; height: 10px; border-radius: 3px; border: 1px solid #d1d5db; background: #f8fafc; }
.cal-legend-dot.holiday { background: #fef2f2; border-color: #fecaca; }
.cal-legend-dot.makeup { background: #eff6ff; border-color: #bfdbfe; }
.cal-legend-tip { margin-left: auto; color: #9ca3af; }
.cal-selected-date { margin-bottom: 10px; padding: 8px 10px; border-radius: 6px; background: #f8fafc; color: #1f2937; font-size: 13px; font-weight: 600; }
.cal-type-options { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 8px; }
.cal-type-btn { padding: 8px 6px; border: 1px solid #d1d5db; border-radius: 6px; background: #fff; color: #374151; font-size: 12px; cursor: pointer; white-space: nowrap; }
.cal-type-btn:hover { border-color: #18a058; color: #166534; }
.cal-type-btn.active { border-color: #18a058; background: #f0faf4; color: #166534; font-weight: 600; box-shadow: 0 0 0 1px rgba(24, 160, 88, .15); }
.cal-type-btn:disabled { opacity: .5; cursor: not-allowed; }
.cal-inline-link { border: none; background: transparent; color: #2563eb; font-size: 12px; cursor: pointer; padding: 0; }
.cal-inline-link:hover { text-decoration: underline; }
.weekday-picker { display: flex; flex-wrap: wrap; gap: 6px; margin-bottom: 12px; }
.weekday-btn { min-width: 36px; height: 30px; padding: 0 8px; border: 1px solid #d1d5db; border-radius: 6px; background: #fff; color: #6b7280; font-size: 12px; cursor: pointer; }
.weekday-btn:hover { border-color: #18a058; color: #166534; }
.weekday-btn.active { border-color: #18a058; background: #18a058; color: #fff; font-weight: 600; }
.cal-time-row { display: flex; align-items: center; gap: 6px; margin-bottom: 8px; }
.cal-time-input { flex: 1; min-width: 0; height: 32px; padding: 0 8px; border: 1px solid #d1d5db; border-radius: 6px; color: #1f2937; font-size: 13px; background: #fff; }
.cal-time-input:focus, .cal-year-input:focus, .cal-date-input:focus, .cal-api-input:focus { outline: none; border-color: #18a058; box-shadow: 0 0 0 2px rgba(24, 160, 88, .12); }
.cal-time-summary { margin-top: 8px; color: #4b5563; font-size: 12px; }
.cal-sync-row { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; }
.cal-year-input, .cal-date-input { height: 32px; padding: 0 8px; border: 1px solid #d1d5db; border-radius: 6px; font-size: 13px; background: #fff; }
.cal-year-input { width: 86px; }
.cal-api-input { flex: 1 1 180px; min-width: 160px; height: 32px; padding: 0 8px; border: 1px solid #d1d5db; border-radius: 6px; font-size: 13px; background: #fff; }
.cal-exception-toolbar { display: flex; flex-wrap: wrap; align-items: center; gap: 8px; margin-bottom: 8px; }
.cal-exception-table { min-width: 0; margin: 0; }
.cal-exception-table th, .cal-exception-table td { padding: 5px 8px; }
.cal-exception-table .cell-actions { white-space: nowrap; }
@media (max-width: 1100px) {
  .cal-layout { grid-template-columns: 1fr; }
  .timeout-form-row { grid-template-columns: 1fr; }
}
</style>