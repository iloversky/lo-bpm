<script setup lang="ts">
import { reactive, ref, watch } from 'vue'
import { NButton, NCheckbox, NInput, NSelect } from 'naive-ui'
import type { ModdleElement } from '@/utils/bpmn/extension'
import { getEngineAttr, setEngineAttr } from '@/utils/bpmn/extension'
import {
  DEPT_SOURCE_OPTIONS,
  PARTICIPANT_TYPE_OPTIONS,
  ROLE_SCOPE_OPTIONS,
  emptyParticipantRule,
  encodeParticipantRule,
  parseParticipantRule,
  validateParticipantRule,
  type DeptSource,
  type ParticipantRuleConfig,
  type ParticipantRuleType,
  type RoleScope
} from '@/utils/bpmn/participant'

/** 分配组：办理人/候选人/候选组/所有人 + formKey 参与者规则结构化编辑（D-12） */
const props = defineProps<{ bo: ModdleElement }>()
const emit = defineEmits<{ (e: 'change'): void }>()

const assignee = ref(getEngineAttr(props.bo, 'assignee'))
const candidateUsers = ref(getEngineAttr(props.bo, 'candidateUsers'))
const candidateGroups = ref(getEngineAttr(props.bo, 'candidateGroups'))
const owner = ref(getEngineAttr(props.bo, 'owner'))

const rule = reactive<ParticipantRuleConfig>(emptyParticipantRule())
const ruleError = ref<string | null>(null)
let syncing = false

function loadFromBo(): void {
  assignee.value = getEngineAttr(props.bo, 'assignee')
  candidateUsers.value = getEngineAttr(props.bo, 'candidateUsers')
  candidateGroups.value = getEngineAttr(props.bo, 'candidateGroups')
  owner.value = getEngineAttr(props.bo, 'owner')
  const parsed = parseParticipantRule(getEngineAttr(props.bo, 'formKey'))
  Object.assign(rule, parsed)
  ruleError.value = validateParticipantRule(rule)
}
loadFromBo()
watch(() => props.bo, loadFromBo)

function writeAttr(name: string, value: string): void {
  setEngineAttr(props.bo, name, value.trim())
  emit('change')
}

function applyRule(): void {
  if (syncing) return
  const error = validateParticipantRule(rule)
  ruleError.value = error
  if (!error) {
    setEngineAttr(props.bo, 'formKey', encodeParticipantRule(rule))
    emit('change')
  }
}

function onTypeChange(value: ParticipantRuleType): void {
  // 类型联动：切换时清空无关字段（仅保留新类型需要输入的默认值）
  const fresh = emptyParticipantRule()
  fresh.type = value
  Object.assign(rule, fresh)
  ruleError.value = validateParticipantRule(rule)
  applyRule()
}

function onDeptSourceChange(value: DeptSource): void {
  rule.deptSource = value
  rule.deptParam = ''
  rule.cascade = false
  applyRule()
}

function onCascadeChange(value: boolean): void {
  rule.cascade = value
  applyRule()
}

function onRoleScopeChange(value: RoleScope): void {
  rule.roleScope = value
  applyRule()
}

function clearRule(): void {
  Object.assign(rule, emptyParticipantRule())
  ruleError.value = null
  setEngineAttr(props.bo, 'formKey', '')
  emit('change')
}
</script>

<template>
  <div class="prop-row">
    <span class="prop-label">办理人（assignee）</span>
    <n-input
      :value="assignee"
      size="small"
      placeholder="登录名或表达式，如 ${nextUser}"
      @update:value="(v: string) => { assignee = v; writeAttr('assignee', v) }"
    />
  </div>
  <div class="prop-row">
    <span class="prop-label">候选人（candidateUsers）</span>
    <n-input
      :value="candidateUsers"
      size="small"
      placeholder="多个登录名用英文逗号分隔"
      @update:value="(v: string) => { candidateUsers = v; writeAttr('candidateUsers', v) }"
    />
  </div>
  <div class="prop-row">
    <span class="prop-label">候选组（candidateGroups）</span>
    <n-input
      :value="candidateGroups"
      size="small"
      placeholder="多个组用英文逗号分隔"
      @update:value="(v: string) => { candidateGroups = v; writeAttr('candidateGroups', v) }"
    />
  </div>
  <div class="prop-row">
    <span class="prop-label">所有人（owner）</span>
    <n-input
      :value="owner"
      size="small"
      placeholder="选填"
      @update:value="(v: string) => { owner = v; writeAttr('owner', v) }"
    />
  </div>

  <div class="prop-subtitle">参与者规则（formKey DSL）</div>
  <div class="prop-row">
    <span class="prop-label">规则类型</span>
    <n-select
      :value="rule.type"
      size="small"
      :options="PARTICIPANT_TYPE_OPTIONS as unknown as Array<{ label: string; value: string }>"
      @update:value="(v: string) => onTypeChange(v as ParticipantRuleType)"
    />
  </div>

  <template v-if="rule.type === 'BPM'">
    <div class="prop-row">
      <span class="prop-label">流程变量名</span>
      <n-input v-model:value="rule.bpmParam" size="small" placeholder="如 nextUser" @update:value="applyRule" />
    </div>
  </template>

  <template v-else-if="rule.type === 'DEPT'">
    <div class="prop-row">
      <span class="prop-label">取人来源</span>
      <n-select
        :value="rule.deptSource"
        size="small"
        :options="DEPT_SOURCE_OPTIONS as unknown as Array<{ label: string; value: string }>"
        @update:value="(v: string) => onDeptSourceChange(v as DeptSource)"
      />
    </div>
    <div v-if="rule.deptSource === 'Bpm'" class="prop-row">
      <span class="prop-label">流程变量名</span>
      <n-input v-model:value="rule.deptParam" size="small" placeholder="如 applyUser" @update:value="applyRule" />
    </div>
    <div class="prop-row">
      <span class="prop-label">组织层级</span>
      <n-input v-model:value="rule.level" size="small" placeholder="如 30" @update:value="applyRule" />
    </div>
    <n-checkbox :checked="rule.cascade" size="small" @update:checked="onCascadeChange">
      级联查找（Casecade）
    </n-checkbox>
  </template>

  <template v-else-if="rule.type === 'ROLE'">
    <div class="prop-row">
      <span class="prop-label">角色范围</span>
      <n-select
        :value="rule.roleScope"
        size="small"
        :options="ROLE_SCOPE_OPTIONS as unknown as Array<{ label: string; value: string }>"
        @update:value="(v: string) => onRoleScopeChange(v as RoleScope)"
      />
    </div>
    <div class="prop-row">
      <span class="prop-label">角色编码</span>
      <n-input v-model:value="rule.roleCode" size="small" placeholder="如 Leader" @update:value="applyRule" />
    </div>
  </template>

  <template v-else-if="rule.type === 'NODE'">
    <div class="prop-row">
      <span class="prop-label">节点 ID</span>
      <n-input v-model:value="rule.nodeId" size="small" placeholder="取该节点已审批人" @update:value="applyRule" />
    </div>
  </template>

  <template v-else-if="rule.type === 'ROLEGRP'">
    <div class="prop-row">
      <span class="prop-label">角色组编码</span>
      <n-input v-model:value="rule.roleGroup" size="small" placeholder="如 GROUP_01" @update:value="applyRule" />
    </div>
  </template>

  <template v-else-if="rule.type === 'CLAZZ'">
    <div class="prop-row">
      <span class="prop-label">扩展内容（原样透传）</span>
      <n-input v-model:value="rule.clazz" size="small" placeholder="如 CLAZZ:com.example.ParticipantHandler" @update:value="applyRule" />
    </div>
  </template>

  <div v-if="ruleError" class="prop-error">{{ ruleError }}</div>
  <div v-if="rule.type" class="prop-hint">
    生成 formKey：{{ encodeParticipantRule(rule) || '（待填写）' }}
    <n-button text size="tiny" type="primary" style="margin-left: 6px" @click="clearRule">清除规则</n-button>
  </div>
</template>