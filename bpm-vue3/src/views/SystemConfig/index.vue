<template>
  <div class="system-config-page">
    <n-card :title="sectionTitle" :bordered="false">
      <div v-if="feedback" class="feedback">{{ feedback }}</div>

      <!-- 引擎系统别管理 -->
      <template v-if="props.tab === 'system-categories'">
        <n-space vertical>
          <div class="toolbar">
            <n-button type="primary" @click="openCategoryDrawer()">新增系统别</n-button>
            <n-button @click="loadCategories">刷新列表</n-button>
          </div>
          <div v-if="categories.length === 0" class="empty">暂无引擎系统别，点击“新增系统别”注册。</div>
          <template v-else>
            <div class="table-scroll"><table class="data-table">
              <thead>
                <tr><th>系统别 ID</th><th>系统别编码</th><th>系统别名称</th><th>状态</th><th>操作</th></tr>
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

      <!-- 业务系统与凭证 -->
      <template v-if="props.tab === 'systems'">
        <n-space vertical>
          <div class="toolbar">
            <n-button type="primary" @click="openSystemDrawer()">新增业务系统</n-button>
            <n-button @click="loadSystems">刷新列表</n-button>
          </div>
          <n-alert v-if="oneTimeSecret" type="warning" title="一次性凭证（仅展示一次，请立即保存）">
            <div v-if="oneTimeSecret.appKey" class="mono">appKey: {{ oneTimeSecret.appKey }}</div>
            <div v-if="oneTimeSecret.appSecret" class="mono">appSecret: {{ oneTimeSecret.appSecret }}</div>
            <div v-if="oneTimeSecret.token" class="mono">token: {{ oneTimeSecret.token }}</div>
          </n-alert>
          <div v-if="systems.length === 0" class="empty">暂无业务系统，点击“新增业务系统”注册。</div>
          <template v-else>
            <div class="table-scroll"><table class="data-table">
              <thead>
                <tr><th>编码</th><th>名称</th><th>授权范围</th><th>状态</th><th>AppKey</th><th>Scopes</th><th>TTL</th><th>IP 白名单</th><th>操作</th></tr>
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

      <!-- 配置中心 -->
      <template v-if="props.tab === 'config'">
        <n-space vertical>
          <div class="filter-bar">
            <n-form-item label="作用域类型" label-placement="left">
              <n-select v-model:value="configFilter.scopeType" :options="SCOPE_TYPE_OPTIONS" placeholder="全部" clearable />
            </n-form-item>
            <n-form-item label="作用域键" label-placement="left">
              <n-input v-model:value="configFilter.scopeKey" placeholder="例如 systemCode / processKey" />
            </n-form-item>
            <n-form-item label="配置 Key" label-placement="left">
              <n-input v-model:value="configFilter.configKey" placeholder="配置项标识" />
            </n-form-item>
            <n-button type="primary" @click="loadConfigItems">查询</n-button>
            <n-button @click="onRefreshConfigCache">刷新缓存</n-button>
          </div>
          <div class="toolbar">
            <n-button type="primary" @click="openConfigDrawer()">新增配置项</n-button>
            <n-button @click="resolveDrawerOpen = true">预览生效值</n-button>
          </div>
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
                      <n-space size="small">
                        <n-button size="tiny" @click="openConfigDrawer(c)">编辑</n-button>
                        <n-button size="tiny" @click="onRollbackConfig(String(c.id))">回滚</n-button>
                        <n-button size="tiny" @click="onDeleteConfig(String(c.id))">删除</n-button>
                      </n-space>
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
              <div class="table-scroll"><table class="data-table">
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

      <!-- 待办通知 -->
      <template v-if="props.tab === 'notify'">
        <n-space vertical>
          <n-card title="通知模板" size="small">
            <div class="toolbar">
              <n-button type="primary" @click="openTemplateDrawer()">新增通知模板</n-button>
            </div>
            <div v-if="notifyTemplates.length === 0" class="empty">暂无通知模板</div>
            <template v-else>
              <div class="table-scroll"><table class="data-table">
                <thead><tr><th>系统</th><th>模板</th><th>名称</th><th>渠道</th><th>标题</th><th>内容</th><th>启用</th><th>操作</th></tr></thead>
                <tbody>
                  <tr v-for="t in notifyTemplatesPager.items" :key="String(t.id)">
                    <td>{{ t.system_code }}</td><td>{{ t.template_code }}</td><td>{{ t.name }}</td><td>{{ t.channel }}</td>
                    <td>{{ t.title_template }}</td><td>{{ t.content_template }}</td><td>{{ t.enabled ? '启用' : '停用' }}</td>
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

          <n-card title="通知策略（GLOBAL / SYSTEM / PROCESS / NODE）" size="small">
            <div class="summary-grid">
              <div><span class="summary-label">生效渠道</span><span>{{ Array.isArray(notifyPolicy.channels) ? notifyPolicy.channels.join('、') || '-' : '-' }}</span></div>
              <div><span class="summary-label">处理地址</span><span class="mono">{{ notifyPolicy.processUrl || '-' }}</span></div>
              <div><span class="summary-label">失败重试</span><span>{{ notifyPolicy.retryMax ?? '-' }} 次</span></div>
              <div><span class="summary-label">重试间隔</span><span>{{ notifyPolicy.retryIntervalSeconds ?? '-' }} 秒</span></div>
            </div>
            <div class="toolbar">
              <n-button type="primary" @click="openNotifyPolicyDrawer">配置通知策略</n-button>
              <n-button @click="loadNotifyPolicy">查询生效策略</n-button>
            </div>
          </n-card>

          <n-card title="测试发送与通知日志" size="small">
            <div class="toolbar">
              <n-button @click="notifyTestDrawerOpen = true">测试发送</n-button>
              <n-button @click="loadNotifyLogs">刷新日志</n-button>
            </div>
            <div v-if="notifyLogs.length === 0" class="empty">暂无通知日志</div>
            <template v-else>
              <div class="table-scroll"><table class="data-table">
                <thead><tr><th>时间</th><th>系统</th><th>模板</th><th>渠道</th><th>目标</th><th>状态</th><th>错误</th><th>操作</th></tr></thead>
                <tbody>
                  <tr v-for="l in notifyLogsPager.items" :key="String(l.id)">
                    <td>{{ formatTime(l.created_at) }}</td><td>{{ l.system_code }}</td><td>{{ l.template_code }}</td><td>{{ l.channel }}</td>
                    <td>{{ l.target }}</td><td>{{ l.status }}</td><td>{{ l.error_message || '-' }}</td>
                    <td><n-button size="tiny" @click="onRetryNotify(String(l.id))">重试</n-button></td>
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
        </n-space>
      </template>

      <!-- 超时与工作日历 -->
      <template v-if="props.tab === 'timeout'">
        <n-space vertical>
          <n-card title="超时策略" size="small">
            <div class="summary-grid">
              <div><span class="summary-label">超时工时</span><span>{{ timeoutPolicyForm.dueHours || '-' }}</span></div>
              <div><span class="summary-label">超时提醒</span><span>{{ timeoutPolicyForm.remindEnabled ? '启用' : '停用' }}</span></div>
              <div><span class="summary-label">提醒次数</span><span>{{ timeoutPolicyForm.remindMaxCount || '0' }} 次</span></div>
              <div><span class="summary-label">提醒间隔</span><span>{{ timeoutPolicyForm.remindIntervalMinutes || '-' }} 分钟</span></div>
              <div><span class="summary-label">超时升级</span><span>{{ timeoutPolicyForm.escalateEnabled ? '启用' : '停用' }}</span></div>
              <div><span class="summary-label">超时自动通过</span><span>{{ timeoutPolicyForm.autoPassEnabled ? '启用' : '停用' }}</span></div>
              <div><span class="summary-label">通知渠道</span><span>{{ formatChannels(timeoutPolicyForm.channels) }}</span></div>
            </div>
            <div class="toolbar">
              <n-button type="primary" @click="timeoutDrawerOpen = true">配置超时策略</n-button>
              <n-button @click="loadTimeoutPolicy">查询生效策略</n-button>
            </div>
          </n-card>

          <n-card title="工作日历与法定节假日" size="small">
            <div class="summary-line">当前日历：{{ calendarSummary }}</div>
            <div class="toolbar">
              <n-button type="primary" @click="holidayDrawerOpen = true">节假日配置</n-button>
              <n-button @click="onEnsureDefaultCalendar">创建 / 查看默认工作日历</n-button>
            </div>
          </n-card>
        </n-space>
      </template>

      <!-- 统一待办 -->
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

      <!-- 外部人员接口 -->
      <template v-if="props.tab === 'identity'">
        <n-space vertical>
          <div class="toolbar">
            <n-button type="primary" @click="openIdentityDrawer()">新增接口配置</n-button>
            <n-button @click="loadIdentities">刷新列表</n-button>
          </div>
          <div class="hint">Mock Server 基础地址：{{ mockBase }}；五类接口：{{ identityCatalog.map((c) => c.interfaceCode + '（' + c.name + '）').join(' / ') }}</div>
          <div v-if="identities.length === 0" class="empty">暂无外部人员接口配置</div>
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

      <!-- 代理配置 -->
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
              <n-button type="primary" @click="agentDrawerOpen = true">编辑代理配置</n-button>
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

    <!-- 系统别新增/编辑抽屉 -->
    <n-drawer v-model:show="categoryDrawerOpen" placement="right" :width="520">
      <n-drawer-content :title="editingCategoryId ? '编辑系统别' : '注册系统别'" :native-scrollbar="false">
        <n-form label-placement="top" :show-feedback="false" class="drawer-form">
          <n-form-item label="系统别编码">
            <n-input v-model:value="categoryForm.sysCode" placeholder="如 ORDER、FINANCE" />
            <div class="field-hint">唯一编码，用于流程归属与外部标识。</div>
          </n-form-item>
          <n-form-item label="系统别名称">
            <n-input v-model:value="categoryForm.sysName" placeholder="如 订单中心" />
          </n-form-item>
          <n-form-item label="启用状态">
            <n-radio-group v-model:value="categoryForm.status">
              <n-radio-button value="1">启用</n-radio-button>
              <n-radio-button value="0">停用</n-radio-button>
            </n-radio-group>
            <div class="field-hint">停用后设计器新建流程时不再可选，已授权流程不受影响。</div>
          </n-form-item>
        </n-form>
        <template #footer>
          <n-space>
            <n-button @click="categoryDrawerOpen = false">取消</n-button>
            <n-button type="primary" @click="submitCategory">{{ editingCategoryId ? '保存修改' : '注册系统别' }}</n-button>
          </n-space>
        </template>
      </n-drawer-content>
    </n-drawer>

    <!-- 业务系统编辑/新增抽屉 -->
    <n-drawer v-model:show="systemDrawerOpen" placement="right" :width="560">
      <n-drawer-content :title="systemDrawerTitle" :native-scrollbar="false">
        <n-form label-placement="top" :show-feedback="false" class="drawer-form">
          <n-form-item label="系统编码">
            <n-input v-model:value="systemForm.systemCode" :disabled="!!editingSystemCode" placeholder="如 ORDER_CENTER" />
            <div class="field-hint">唯一标识，注册后不可修改；用于接口鉴权和流程归属。</div>
          </n-form-item>
          <n-form-item label="系统名称">
            <n-input v-model:value="systemForm.systemName" placeholder="业务系统展示名称" />
          </n-form-item>
          <n-form-item label="授权引擎系统别">
            <n-select
              v-model:value="systemForm.categoryIds"
              multiple
              filterable
              clearable
              :options="categorySelectOptions"
              placeholder="可多选，数据来自系统别管理"
            />
            <div class="field-hint">外围业务系统凭此凭证可调用所选系统别下的流程；系统别数据来自系统别管理（act_system）。</div>
          </n-form-item>
          <n-form-item label="授权流程模板">
            <n-select
              v-model:value="systemForm.processKeys"
              multiple
              filterable
              clearable
              :options="processSelectOptions"
              placeholder="可多选，数据来自已部署流程模板"
            />
            <div class="field-hint">按具体流程模板授权；与系统别授权为并集。未配置任何授权时兼容旧凭证（不限制）。</div>
          </n-form-item>
          <n-form-item label="联系人">
            <n-input v-model:value="systemForm.contact" placeholder="业务系统负责人" />
          </n-form-item>
          <n-form-item label="允许的访问范围（Scopes）">
            <n-input v-model:value="systemForm.allowedScopes" placeholder="* 或 flow:read,flow:write" />
            <div class="field-hint">多个 scope 用逗号分隔；* 表示不限制。</div>
          </n-form-item>
          <n-form-item label="Token 有效期（分钟）">
            <n-input v-model:value="systemForm.tokenTtlMinutes" placeholder="默认 60" />
            <div class="field-hint">访问令牌的默认有效期，范围由后端校验。</div>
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
            <n-input v-model:value="tokenForm.ttlMinutes" placeholder="ACCESS 类型可选，留空使用系统默认" />
          </n-form-item>
          <n-form-item label="流程资源授权方式">
            <n-radio-group v-model:value="tokenForm.grantMode">
              <n-radio-button value="inherit">继承凭证授权</n-radio-button>
              <n-radio-button value="custom">收窄授权范围</n-radio-button>
            </n-radio-group>
            <div class="field-hint">默认继承业务系统凭证授权；收窄时只能选择凭证已授权范围内的系统别 / 流程模板。</div>
          </n-form-item>
          <template v-if="tokenForm.grantMode === 'custom'">
            <n-form-item label="Token 授权系统别">
              <n-select
                v-model:value="tokenForm.categoryIds"
                multiple
                filterable
                clearable
                :options="categorySelectOptions"
                placeholder="可多选，需在凭证授权范围内"
              />
            </n-form-item>
            <n-form-item label="Token 授权流程模板">
              <n-select
                v-model:value="tokenForm.processKeys"
                multiple
                filterable
                clearable
                :options="processSelectOptions"
                placeholder="可多选，需在凭证授权范围内"
              />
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
                <td>{{ t.status }}</td>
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
            <n-select v-model:value="configForm.scopeType" :options="SCOPE_TYPE_OPTIONS" />
            <div class="field-hint">决定配置生效范围：GLOBAL 全局、SYSTEM 系统、PROCESS 流程、NODE 节点。</div>
          </n-form-item>
          <n-form-item label="作用域键">
            <n-input v-model:value="configForm.scopeKey" placeholder="GLOBAL / systemCode / processKey / nodeId" />
            <div class="field-hint">GLOBAL 作用域固定填 GLOBAL。</div>
          </n-form-item>
          <n-form-item label="配置 Key">
            <n-input v-model:value="configForm.configKey" placeholder="如 notify.email.enabled" />
          </n-form-item>
          <n-form-item label="配置值">
            <n-input v-model:value="configForm.value" type="textarea" :autosize="{ minRows: 2, maxRows: 6 }" placeholder="按值类型填写，JSON 需为合法 JSON" />
          </n-form-item>
          <n-form-item label="值类型">
            <n-select v-model:value="configForm.valueType" :options="VALUE_TYPE_OPTIONS" />
          </n-form-item>
          <n-form-item label="说明">
            <n-input v-model:value="configForm.description" type="textarea" :autosize="{ minRows: 2, maxRows: 4 }" placeholder="说明该配置的用途和影响范围" />
          </n-form-item>
          <n-form-item label="敏感字段">
            <n-radio-group v-model:value="configForm.secret">
              <n-radio-button :value="false">否</n-radio-button>
              <n-radio-button :value="true">是</n-radio-button>
            </n-radio-group>
            <div class="field-hint">敏感值将加密存储，并在列表和审计中脱敏展示。</div>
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
            <n-input v-model:value="resolveForm.key" placeholder="要解析的配置 Key" />
          </n-form-item>
          <n-form-item label="系统编码">
            <n-input v-model:value="resolveForm.systemCode" placeholder="systemCode，可选" />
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
          <n-form-item label="所属系统">
            <n-input v-model:value="templateForm.systemCode" placeholder="缺省 GLOBAL" />
          </n-form-item>
          <n-form-item label="模板编码">
            <n-input v-model:value="templateForm.templateCode" placeholder="唯一编码，如 TASK_CREATED_EMAIL" />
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
      <n-drawer-content title="配置通知策略" :native-scrollbar="false">
        <n-form label-placement="top" :show-feedback="false" class="drawer-form">
          <n-form-item label="系统编码">
            <n-input v-model:value="notifyPolicyForm.systemCode" placeholder="systemCode，留空表示全局" />
          </n-form-item>
          <n-form-item label="流程 Key">
            <n-input v-model:value="notifyPolicyForm.processKey" placeholder="processKey，可选" />
          </n-form-item>
          <n-form-item label="节点 ID">
            <n-input v-model:value="notifyPolicyForm.nodeId" placeholder="nodeId，可选" />
            <div class="field-hint">作用域按 节点 → 流程 → 系统 → 全局 逐级覆盖。</div>
          </n-form-item>
          <n-form-item label="通知渠道">
            <n-select v-model:value="notifyPolicyForm.channels" :options="CHANNEL_OPTIONS" multiple clearable placeholder="可多选" />
          </n-form-item>
          <n-form-item label="业务处理地址">
            <n-input v-model:value="notifyPolicyForm.processUrl" placeholder="/task/todo?taskId=${taskId}" />
            <div class="field-hint">支持 ${taskId} 变量；用于通知模板中的 processUrl。</div>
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

    <!-- 通知测试发送抽屉 -->
    <n-drawer v-model:show="notifyTestDrawerOpen" placement="right" :width="520">
      <n-drawer-content title="测试发送通知" :native-scrollbar="false">
        <n-form label-placement="top" :show-feedback="false" class="drawer-form">
          <n-form-item label="系统编码">
            <n-input v-model:value="notifyTest.systemCode" placeholder="缺省 GLOBAL" />
          </n-form-item>
          <n-form-item label="模板编码">
            <n-input v-model:value="notifyTest.templateCode" placeholder="已配置的通知模板编码" />
          </n-form-item>
          <n-form-item label="通知渠道">
            <n-select v-model:value="notifyTest.channel" :options="CHANNEL_OPTIONS" />
          </n-form-item>
          <n-form-item label="接收目标">
            <n-input v-model:value="notifyTest.target" placeholder="邮箱 / 手机号 / 账号" />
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
    <n-drawer v-model:show="timeoutDrawerOpen" placement="right" :width="620">
      <n-drawer-content title="配置超时策略" :native-scrollbar="false">
        <n-form label-placement="top" :show-feedback="false" class="drawer-form">
          <n-form-item label="系统编码">
            <n-input v-model:value="timeoutPolicyForm.systemCode" placeholder="systemCode，留空表示全局" />
          </n-form-item>
          <n-form-item label="流程 Key">
            <n-input v-model:value="timeoutPolicyForm.processKey" placeholder="processKey，可选" />
          </n-form-item>
          <n-form-item label="节点 ID">
            <n-input v-model:value="timeoutPolicyForm.nodeId" placeholder="nodeId，可选" />
            <div class="field-hint">节点级策略优先于流程级、系统级和全局策略。</div>
          </n-form-item>
          <n-form-item label="超时工时（dueHours）">
            <n-input v-model:value="timeoutPolicyForm.dueHours" placeholder="如 8 表示 1 个工作日" />
          </n-form-item>
          <n-form-item label="超时提醒">
            <n-radio-group v-model:value="timeoutPolicyForm.remindEnabled">
              <n-radio-button :value="true">启用</n-radio-button>
              <n-radio-button :value="false">停用</n-radio-button>
            </n-radio-group>
          </n-form-item>
          <n-form-item label="提醒最多次数">
            <n-input v-model:value="timeoutPolicyForm.remindMaxCount" placeholder="0 表示不限制" />
          </n-form-item>
          <n-form-item label="提醒间隔（分钟）">
            <n-input v-model:value="timeoutPolicyForm.remindIntervalMinutes" placeholder="1~43200，默认 60" />
          </n-form-item>
          <n-form-item label="超时升级">
            <n-radio-group v-model:value="timeoutPolicyForm.escalateEnabled">
              <n-radio-button :value="true">启用</n-radio-button>
              <n-radio-button :value="false">停用</n-radio-button>
            </n-radio-group>
          </n-form-item>
          <n-form-item label="升级目标表达式">
            <n-input v-model:value="timeoutPolicyForm.escalationExpression" placeholder="缺省 deptLeader:办理人" />
            <div class="field-hint">定义超时后升级给谁处理，如 deptLeader:${assignee}。</div>
          </n-form-item>
          <n-form-item label="超时自动通过">
            <n-radio-group v-model:value="timeoutPolicyForm.autoPassEnabled">
              <n-radio-button :value="true">启用</n-radio-button>
              <n-radio-button :value="false">停用</n-radio-button>
            </n-radio-group>
            <div class="field-hint">启用后，到达超时时间将按策略自动通过当前任务。</div>
          </n-form-item>
          <n-form-item label="领导查询接口地址">
            <n-input v-model:value="timeoutPolicyForm.leaderApiUrl" placeholder="可选，用于解析上级审批人" />
          </n-form-item>
          <n-form-item label="通知渠道">
            <n-select v-model:value="timeoutPolicyForm.channels" :options="CHANNEL_OPTIONS" multiple clearable placeholder="可多选" />
          </n-form-item>
        </n-form>
        <template #footer>
          <n-space>
            <n-button @click="timeoutDrawerOpen = false">取消</n-button>
            <n-button type="primary" @click="onSaveTimeoutPolicy">保存超时策略</n-button>
          </n-space>
        </template>
      </n-drawer-content>
    </n-drawer>

    <!-- 节假日与工作日历抽屉 -->
    <n-drawer v-model:show="holidayDrawerOpen" placement="right" :width="580">
      <n-drawer-content title="节假日配置与同步" :native-scrollbar="false">
        <n-form label-placement="top" :show-feedback="false" class="drawer-form">
          <n-form-item label="系统编码">
            <n-input v-model:value="holidayForm.systemCode" placeholder="可选，留空表示全局" />
          </n-form-item>
          <n-form-item label="节假日来源">
            <n-select v-model:value="holidayForm.source" :options="HOLIDAY_SOURCE_OPTIONS" />
            <div class="field-hint">MANUAL 适合手工维护法定节假日；API 适合接入外部节假日服务。</div>
          </n-form-item>
          <template v-if="holidayForm.source === 'API'">
            <n-form-item label="节假日接口地址">
              <n-input v-model:value="holidayForm.apiUrl" placeholder="API 来源时填写接口 URL" />
            </n-form-item>
            <n-form-item label="同步年份">
              <n-input v-model:value="holidayForm.year" placeholder="如 2027，API 同步可选" />
            </n-form-item>
          </template>
          <template v-else>
            <n-form-item label="法定节假日日期">
              <n-input v-model:value="holidayForm.holidaysText" type="textarea" :autosize="{ minRows: 4, maxRows: 10 }" placeholder="每行一个 yyyy-MM-dd，例如 2027-01-01" />
            </n-form-item>
            <n-form-item label="调休补班日期">
              <n-input v-model:value="holidayForm.extraWorkdaysText" type="textarea" :autosize="{ minRows: 3, maxRows: 8 }" placeholder="每行一个 yyyy-MM-dd" />
              <div class="field-hint">补班日期计入工作日，用于超时工时计算。</div>
            </n-form-item>
          </template>
        </n-form>
        <template #footer>
          <n-space>
            <n-button @click="holidayDrawerOpen = false">取消</n-button>
            <n-button @click="onSaveHolidaySource">保存来源配置</n-button>
            <n-button type="primary" @click="onSyncHolidays">同步节假日</n-button>
          </n-space>
        </template>
      </n-drawer-content>
    </n-drawer>

    <!-- 统一待办配置抽屉 -->
    <n-drawer v-model:show="todoDrawerOpen" placement="right" :width="600">
      <n-drawer-content title="编辑统一待办配置" :native-scrollbar="false">
        <n-form label-placement="top" :show-feedback="false" class="drawer-form">
          <n-form-item label="系统编码">
            <n-input v-model:value="todoForm.systemCode" placeholder="留空表示 GLOBAL" />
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

    <!-- 外部人员接口配置抽屉 -->
    <n-drawer v-model:show="identityDrawerOpen" placement="right" :width="620">
      <n-drawer-content title="新增 / 编辑外部人员接口" :native-scrollbar="false">
        <n-form label-placement="top" :show-feedback="false" class="drawer-form">
          <n-form-item label="系统编码">
            <n-input v-model:value="identityForm.systemCode" placeholder="GLOBAL 表示全局默认，或填业务系统编码" />
          </n-form-item>
          <n-form-item label="接口类型">
            <n-select v-model:value="identityForm.interfaceCode" :options="identityOptions" placeholder="选择外部人员接口类型" />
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

    <!-- 代理配置抽屉 -->
    <n-drawer v-model:show="agentDrawerOpen" placement="right" :width="620">
      <n-drawer-content title="编辑代理配置" :native-scrollbar="false">
        <n-form label-placement="top" :show-feedback="false" class="drawer-form">
          <n-form-item label="作用域类型">
            <n-select v-model:value="agentForm.scopeType" :options="AGENT_SCOPE_OPTIONS" />
          </n-form-item>
          <n-form-item label="作用域键">
            <n-input v-model:value="agentForm.scopeKey" placeholder="GLOBAL / systemCode / processKey" />
          </n-form-item>
          <n-form-item label="系统编码">
            <n-input v-model:value="agentForm.systemCode" placeholder="systemCode，可选" />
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
            <n-button type="primary" @click="onSaveAgentConfig">保存代理配置</n-button>
          </n-space>
        </template>
      </n-drawer-content>
    </n-drawer>
  </div>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch, type Ref } from 'vue'
import {
  NAlert, NButton, NCard, NDrawer, NDrawerContent, NForm, NFormItem, NInput, NPagination,
  NRadioButton, NRadioGroup, NSelect, NSpace
} from 'naive-ui'
import {
  createSystemCategory, deleteConfigItem, deleteIdentityInterface, deleteSystemCategory, dispatchTodo,
  ensureDefaultCalendar, getAgentConfig, getCalendarConfig,
  getNotifyPolicy, getTimeoutPolicy, getTodoConfig, getTodoMonitor, issueAdminToken, listAdminSystems, listAdminTokens,
  listAgentAudit, listConfigAudit, listConfigItems, listIdentityCatalog, listIdentityInterfaces, listNotifyLogs,
  listNotifyTemplates, listProcessTemplateOptions, listSystemCategories, listTodoEvents, queryAgent, refreshConfigCache,
  registerAdminSystem, resolveConfig,
  retryNotifyLog, revokeAdminToken, rollbackConfigItem, rotateAdminToken, rotateAppSecret, saveAgentConfig,
  saveConfigItem, saveHolidaySource, saveIdentityInterface, saveNotifyPolicy, saveNotifyTemplate, saveTimeoutPolicy,
  saveTodoConfig, syncHolidays, testAgentConfig, testIdentityInterface, testPushTodo, testSendNotify, updateAdminSystem,
  updateSystemCategory
} from '@/api/systemConfig'

export type SystemConfigTab = 'system-categories' | 'systems' | 'config' | 'notify' | 'timeout' | 'todo' | 'identity' | 'agent'
const SECTION_TITLES: Record<SystemConfigTab, string> = {
  'system-categories': '系统别管理',
  systems: '业务系统与凭证',
  config: '配置中心',
  notify: '待办通知',
  timeout: '超时与工作日历',
  todo: '统一待办',
  identity: '外部人员接口',
  agent: '代理配置'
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
const formatChannels = (v: unknown): string => (Array.isArray(v) ? v.join('、') || '-' : String(v || '-'))

function ok(message: string): void {
  feedback.value = message
}
function fail(e: unknown): void {
  feedback.value = `操作失败：${e instanceof Error ? e.message : String(e)}`
}
function lines(text: string): string[] {
  return text.split(/\r?\n/).map((s) => s.trim()).filter((s) => s.length > 0)
}

// ---- Q-19 引擎系统别管理 ----
const categories = ref<Record<string, unknown>[]>([])
const processTemplates = ref<Record<string, unknown>[]>([])
const categoryDrawerOpen = ref(false)
const editingCategoryId = ref('')
const categoryForm = reactive<Record<string, string>>({ sysCode: '', sysName: '', status: '1' })
const categorySelectOptions = computed(() =>
  categories.value.map((c) => ({
    label: `${String(c.sysName || '')}（${String(c.sysCode || '')}${c.enabled === false ? '·已停用' : ''}）`,
    value: String(c.id)
  }))
)
const processSelectOptions = computed(() =>
  processTemplates.value.map((p) => ({
    label: `${String(p.processName || p.processKey || '')}（${String(p.processKey || '')}${p.version ? ' · v' + String(p.version) : ''}）`,
    value: String(p.processKey)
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
    fail(new Error('系统别名称和编码不能为空'))
    return
  }
  try {
    const body = { sysName: categoryForm.sysName.trim(), sysCode: categoryForm.sysCode.trim(), status: categoryForm.status }
    if (editingCategoryId.value) {
      await updateSystemCategory(editingCategoryId.value, body)
      ok('系统别已更新')
    } else {
      await createSystemCategory(body)
      ok('系统别已注册')
    }
    categoryDrawerOpen.value = false
    await loadCategories()
    await loadProcessTemplates()
  } catch (e) { fail(e) }
}
async function onDeleteCategory(c: Record<string, unknown>): Promise<void> {
  try {
    await deleteSystemCategory(String(c.id))
    ok('系统别已删除')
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
    parts.push(`系统别：${names.join('、')}`)
  }
  if (procs.length > 0) parts.push(`流程：${procs.join('、')}`)
  return parts.join('；')
}
function formatTokenGrant(t: Record<string, unknown>): string {
  const cats = Array.isArray(t.categoryIds) ? (t.categoryIds as string[]) : []
  const procs = Array.isArray(t.processKeys) ? (t.processKeys as string[]) : []
  if (cats.length === 0 && procs.length === 0) return '继承凭证授权'
  const parts: string[] = []
  if (cats.length > 0) parts.push(`系统别：${cats.join('、')}`)
  if (procs.length > 0) parts.push(`流程：${procs.join('、')}`)
  return parts.join('；')
}

// ---- Q-19 业务系统与凭证 ----
const systems = ref<Record<string, unknown>[]>([])
const editingSystemCode = ref('')
const systemGrantHadConfig = ref(false)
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
  editingSystemCode.value && editingSystemCode.value === systemForm.systemCode ? '编辑业务系统' : '注册业务系统'
)

async function loadSystems(): Promise<void> {
  try {
    systems.value = await listAdminSystems()
  } catch (e) { fail(e) }
}
function resetSystemForm(): void {
  editingSystemCode.value = ''
  systemGrantHadConfig.value = false
  Object.assign(systemForm, {
    systemCode: '', systemName: '', categoryIds: [], processKeys: [], contact: '', allowedScopes: '',
    tokenTtlMinutes: '60', ipWhitelist: '', status: 'ENABLED'
  })
}
function editSystem(s: Record<string, unknown>): void {
  editingSystemCode.value = String(s.systemCode)
  const categoryIds = Array.isArray(s.categoryIds) ? [...(s.categoryIds as string[])] : []
  const processKeys = Array.isArray(s.processKeys) ? [...(s.processKeys as string[])] : []
  systemGrantHadConfig.value = categoryIds.length > 0 || processKeys.length > 0
  Object.assign(systemForm, {
    systemCode: String(s.systemCode || ''), systemName: String(s.systemName || ''),
    categoryIds, processKeys, contact: String(s.contact || ''),
    allowedScopes: String(s.allowedScopes || ''), tokenTtlMinutes: String(s.tokenTtlMinutes ?? 60),
    ipWhitelist: String(s.ipWhitelist || ''), status: String(s.status || 'ENABLED')
  })
}
async function openSystemDrawer(s?: Record<string, unknown>): Promise<void> {
  if (s) editSystem(s)
  else resetSystemForm()
  systemDrawerOpen.value = true
  await ensureGrantOptions()
}
async function submitSystem(): Promise<void> {
  try {
    const editing = !!(editingSystemCode.value && editingSystemCode.value === systemForm.systemCode)
    const categoryIds = Array.isArray(systemForm.categoryIds) ? [...systemForm.categoryIds] : []
    const processKeys = Array.isArray(systemForm.processKeys) ? [...systemForm.processKeys] : []
    const hasGrant = categoryIds.length > 0 || processKeys.length > 0
    if (!hasGrant) {
      if (!editing) {
        fail(new Error('请至少选择一个授权引擎系统别或流程模板'))
        return
      }
      if (systemGrantHadConfig.value) {
        fail(new Error('请至少保留一个授权引擎系统别或流程模板'))
        return
      }
    }
    const body: Record<string, unknown> = {
      systemCode: systemForm.systemCode,
      systemName: systemForm.systemName,
      contact: systemForm.contact,
      allowedScopes: systemForm.allowedScopes,
      tokenTtlMinutes: systemForm.tokenTtlMinutes ? Number(systemForm.tokenTtlMinutes) : undefined,
      ipWhitelist: systemForm.ipWhitelist,
      status: systemForm.status
    }
    if (hasGrant) {
      body.categoryIds = categoryIds
      body.processKeys = processKeys
    }
    if (editing) {
      await updateAdminSystem(editingSystemCode.value, body)
      ok('业务系统已更新')
    } else {
      const created = await registerAdminSystem(body)
      oneTimeSecret.value = { appKey: created.appKey, appSecret: created.appSecret }
      ok('业务系统已注册（一次性 appSecret 见下方提示）')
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
      if (categoryIds.length === 0 && processKeys.length === 0) {
        fail(new Error('收窄授权时请至少选择一个系统别或流程模板'))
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

// ---- Q-20 配置中心 ----
const configFilter = reactive({ scopeType: '', scopeKey: '', configKey: '' })
const configItems = ref<Record<string, unknown>[]>([])
const configAudit = ref<Record<string, unknown>[]>([])
const configDrawerOpen = ref(false)
const resolveDrawerOpen = ref(false)
const configForm = reactive<Record<string, any>>({
  scopeType: 'GLOBAL', scopeKey: 'GLOBAL', configKey: '', value: '', valueType: 'STRING', description: '', secret: false, enabled: true
})
const resolveForm = reactive({ key: '', systemCode: '', processKey: '', nodeId: '' })
function resetConfigForm(): void {
  Object.assign(configForm, {
    scopeType: 'GLOBAL', scopeKey: 'GLOBAL', configKey: '', value: '', valueType: 'STRING', description: '', secret: false, enabled: true
  })
}
function openConfigDrawer(item?: Record<string, unknown>): void {
  if (item) {
    Object.assign(configForm, {
      scopeType: String(item.scopeType || 'GLOBAL'), scopeKey: String(item.scopeKey || 'GLOBAL'),
      configKey: String(item.configKey || ''), value: String(item.value ?? ''), valueType: String(item.valueType || 'STRING'),
      description: String(item.description || ''), secret: !!item.secret, enabled: item.enabled !== false
    })
  } else {
    resetConfigForm()
  }
  configDrawerOpen.value = true
}
async function loadConfigItems(): Promise<void> {
  try {
    configItems.value = await listConfigItems({ ...configFilter })
    configAudit.value = await listConfigAudit({ configKey: configFilter.configKey, scopeType: configFilter.scopeType, scopeKey: configFilter.scopeKey, limit: 50 })
  } catch (e) { fail(e) }
}
async function onSaveConfig(): Promise<void> {
  try {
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

// ---- Q-21 待办通知 ----
const notifyTemplates = ref<Record<string, unknown>[]>([])
const notifyPolicy = ref<Record<string, unknown>>({})
const notifyLogs = ref<Record<string, unknown>[]>([])
const templateDrawerOpen = ref(false)
const notifyPolicyDrawerOpen = ref(false)
const notifyTestDrawerOpen = ref(false)
const templateForm = reactive<Record<string, any>>({
  systemCode: 'GLOBAL', templateCode: '', name: '', channel: 'EMAIL', titleTemplate: '', contentTemplate: '', actionUrlTemplate: '', enabled: true
})
const notifyPolicyForm = reactive<Record<string, any>>({
  systemCode: '', processKey: '', nodeId: '', channels: ['EMAIL', 'DINGTALK'], processUrl: '/task/todo?taskId=${taskId}', retryMax: '3', retryIntervalSeconds: '60'
})
const notifyTest = reactive({ systemCode: 'GLOBAL', templateCode: '', channel: 'EMAIL', target: '' })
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
      systemCode: 'GLOBAL', templateCode: '', name: '', channel: 'EMAIL', titleTemplate: '',
      contentTemplate: '', actionUrlTemplate: '', enabled: true
    })
  }
  templateDrawerOpen.value = true
}
async function openNotifyPolicyDrawer(): Promise<void> {
  notifyPolicyDrawerOpen.value = true
  await loadNotifyPolicy()
}
async function loadNotify(): Promise<void> {
  try {
    notifyTemplates.value = await listNotifyTemplates()
    await loadNotifyPolicy()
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
async function loadNotifyPolicy(): Promise<void> {
  try {
    const p = await getNotifyPolicy({ systemCode: notifyPolicyForm.systemCode, processKey: notifyPolicyForm.processKey, nodeId: notifyPolicyForm.nodeId })
    notifyPolicy.value = p
    Object.assign(notifyPolicyForm, {
      channels: Array.isArray(p.channels) ? [...p.channels] : [],
      processUrl: String(p.processUrl ?? '/task/todo?taskId=${taskId}'),
      retryMax: String(p.retryMax ?? 3),
      retryIntervalSeconds: String(p.retryIntervalSeconds ?? 60)
    })
  } catch (e) { fail(e) }
}
async function onSaveNotifyPolicy(): Promise<void> {
  try {
    await saveNotifyPolicy({
      systemCode: notifyPolicyForm.systemCode, processKey: notifyPolicyForm.processKey, nodeId: notifyPolicyForm.nodeId,
      channels: Array.isArray(notifyPolicyForm.channels) ? notifyPolicyForm.channels : [],
      processUrl: notifyPolicyForm.processUrl, retryMax: Number(notifyPolicyForm.retryMax), retryIntervalSeconds: Number(notifyPolicyForm.retryIntervalSeconds)
    })
    ok('通知策略已保存')
    notifyPolicyDrawerOpen.value = false
    await loadNotifyPolicy()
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

// ---- Q-22 超时与工作日历 ----
const timeoutDrawerOpen = ref(false)
const holidayDrawerOpen = ref(false)
const timeoutPolicyForm = reactive<Record<string, any>>({
  systemCode: '', processKey: '', nodeId: '', dueHours: '', remindEnabled: true, remindMaxCount: '3',
  remindIntervalMinutes: '60', escalateEnabled: false, escalationExpression: '', autoPassEnabled: false, leaderApiUrl: '', channels: ['EMAIL', 'DINGTALK']
})
const holidayForm = reactive({ systemCode: '', source: 'MANUAL', apiUrl: '', year: '', holidaysText: '', extraWorkdaysText: '' })
const calendarConfig = ref<Record<string, unknown>>({})
const calendarSummary = computed(() => {
  const calendar = calendarConfig.value.calendar as Record<string, any> | undefined
  if (!calendar) return '未创建（请先创建默认工作日历）'
  return `${calendar.calendarCode} v${calendar.version} · 工作日 ${calendar.workdays} · 节假日 ${(calendar.holidays || []).join(', ') || '无'}`
})
async function loadTimeoutPolicy(): Promise<void> {
  try {
    const p = await getTimeoutPolicy({ systemCode: timeoutPolicyForm.systemCode, processKey: timeoutPolicyForm.processKey, nodeId: timeoutPolicyForm.nodeId })
    Object.assign(timeoutPolicyForm, {
      dueHours: String(p.dueHours ?? ''), remindEnabled: !!p.remindEnabled, remindMaxCount: String(p.remindMaxCount ?? 0),
      remindIntervalMinutes: String(p.remindIntervalMinutes ?? 60), escalateEnabled: !!p.escalateEnabled,
      escalationExpression: String(p.escalationExpression ?? ''), autoPassEnabled: !!p.autoPassEnabled,
      leaderApiUrl: String(p.leaderApiUrl ?? ''), channels: Array.isArray(p.channels) ? [...p.channels] : []
    })
  } catch (e) { fail(e) }
}
async function onSaveTimeoutPolicy(): Promise<void> {
  try {
    await saveTimeoutPolicy({
      ...timeoutPolicyForm,
      remindMaxCount: Number(timeoutPolicyForm.remindMaxCount || 0),
      remindIntervalMinutes: Number(timeoutPolicyForm.remindIntervalMinutes || 60),
      channels: Array.isArray(timeoutPolicyForm.channels) ? timeoutPolicyForm.channels : []
    })
    ok('超时策略已保存（节点级优先于系统级/全局）')
    timeoutDrawerOpen.value = false
    await loadTimeoutPolicy()
  } catch (e) { fail(e) }
}
async function onEnsureDefaultCalendar(): Promise<void> {
  try {
    const r = await ensureDefaultCalendar()
    ok(`默认工作日历：${r.calendarCode} v${r.version}（${r.workdays}，${r.morningStart}-${r.morningEnd} / ${r.afternoonStart}-${r.afternoonEnd}）`)
    await loadCalendarConfig()
  } catch (e) { fail(e) }
}
async function loadCalendarConfig(): Promise<void> {
  try { calendarConfig.value = await getCalendarConfig({ calendarCode: 'DEFAULT', scope: 'GLOBAL', systemCode: holidayForm.systemCode }) } catch (e) { fail(e) }
}
async function onSaveHolidaySource(): Promise<void> {
  try {
    await saveHolidaySource({ systemCode: holidayForm.systemCode, source: holidayForm.source, apiUrl: holidayForm.apiUrl })
    ok('节假日来源已保存')
    holidayDrawerOpen.value = false
    await loadCalendarConfig()
  } catch (e) { fail(e) }
}
async function onSyncHolidays(): Promise<void> {
  try {
    const body: Record<string, unknown> = {
      calendarCode: 'DEFAULT', scope: 'GLOBAL', systemCode: holidayForm.systemCode, source: holidayForm.source,
      year: holidayForm.year, holidays: lines(holidayForm.holidaysText), extraWorkdays: lines(holidayForm.extraWorkdaysText)
    }
    const r = await syncHolidays(body)
    ok(`节假日同步完成（${r.source}）`)
    holidayDrawerOpen.value = false
    await loadCalendarConfig()
  } catch (e) { fail(e) }
}

// ---- Q-23 统一待办 ----
const todoDrawerOpen = ref(false)
const todoForm = reactive<Record<string, any>>({
  systemCode: '', pushUrl: '', completeUrl: '', authType: 'NONE', authToken: '', timeoutMs: '3000', maxRetry: '5', enabled: true
})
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
    ok('统一待办配置已保存（已同步维护 TASK_CREATED / TASK_COMPLETED 订阅）')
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

// ---- Q-24 外部人员接口 ----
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
    ok('外部人员接口配置已保存')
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

// ---- Q-25 代理配置 ----
const agentDrawerOpen = ref(false)
const agentForm = reactive<Record<string, any>>({
  scopeType: 'GLOBAL', scopeKey: 'GLOBAL', systemCode: '', processKey: '', endpoint: '', authType: 'NONE',
  authToken: '', timeoutMs: '3000', cacheTtlSeconds: '60', fallback: 'KEEP_ASSIGNEE', enabled: false
})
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
    await saveAgentConfig({ ...agentForm, timeoutMs: Number(agentForm.timeoutMs || 3000), cacheTtlSeconds: Number(agentForm.cacheTtlSeconds || 60) })
    ok('代理配置已保存')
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
const notifyTemplatesPager = usePager(notifyTemplates)
const notifyLogsPager = usePager(notifyLogs)
const todoEventsPager = usePager(todoEvents)
const identitiesPager = usePager(identities)
const agentAuditPager = usePager(agentAudit)

async function loadTab(): Promise<void> {
  feedback.value = ''
  switch (props.tab) {
    case 'system-categories': await loadCategories(); break
    case 'systems': await loadSystems(); break
    case 'config': await loadConfigItems(); break
    case 'notify': await loadNotify(); break
    case 'timeout': await Promise.all([loadTimeoutPolicy(), loadCalendarConfig()]); break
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
.table-scroll { width: 100%; overflow-x: auto; }
.data-table { width: 100%; min-width: 760px; border-collapse: collapse; margin: 10px 0; font-size: 12px; }
.data-table th, .data-table td { border: 1px solid #e5e7eb; padding: 6px 8px; text-align: left; vertical-align: top; }
.data-table th { background: #f7f8fa; font-weight: 600; }
.mono { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; word-break: break-all; }
.hint { margin-top: 8px; color: #666; font-size: 12px; line-height: 1.6; }
.empty { padding: 20px 0; text-align: center; color: #888; font-size: 13px; }
.pager { display: flex; justify-content: flex-end; margin-top: 10px; }
.summary-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(240px, 1fr)); gap: 8px 16px; padding: 8px 0; font-size: 13px; }
.summary-grid > div { display: flex; gap: 8px; align-items: flex-start; min-width: 0; }
.summary-label { color: #888; flex-shrink: 0; }
.summary-line { padding: 4px 0; font-size: 13px; line-height: 1.6; }
.drawer-form :deep(.n-form-item) { margin-bottom: 14px; }
.drawer-form :deep(.n-form-item-blank) { display: block; }
.drawer-form :deep(.n-select) { width: 100%; }
.field-hint { margin-top: 6px; color: #888; font-size: 12px; line-height: 1.5; }
.drawer-section-title { margin: 16px 0 8px; font-size: 14px; font-weight: 600; }
</style>