# -*- coding: utf-8 -*-
"""生成《lo-bpm 端到端操作手册》Word 文档。"""
import os
from docx import Document
from docx.shared import Pt, Cm, RGBColor
from docx.enum.text import WD_ALIGN_PARAGRAPH, WD_BREAK
from docx.enum.table import WD_TABLE_ALIGNMENT
from docx.enum.section import WD_SECTION
from docx.oxml.ns import qn
from docx.oxml import OxmlElement

BASE = r'D:\workspace\lo-bpm\docs\使用手册'
SHOT = os.path.join(BASE, 'assets', 'screenshots')
E2E = os.path.join(SHOT, 'e2e')
OUT = os.path.join(BASE, 'lo-bpm 端到端操作手册.docx')

doc = Document()

# ---------- 页面与默认样式 ----------
sec = doc.sections[0]
sec.page_height = Cm(29.7)
sec.page_width = Cm(21.0)
for side in ('top_margin', 'bottom_margin', 'left_margin', 'right_margin'):
    setattr(sec, side, Cm(2.5))

normal = doc.styles['Normal']
normal.font.name = 'Times New Roman'
normal.font.size = Pt(12)
normal.element.rPr.rFonts.set(qn('w:eastAsia'), '宋体')
normal.paragraph_format.line_spacing = 1.5
normal.paragraph_format.space_before = Pt(0)
normal.paragraph_format.space_after = Pt(0)


def set_run_font(run, cn='宋体', size=12, bold=False):
    run.font.name = 'Times New Roman'
    run.font.size = Pt(size)
    run.font.bold = bold
    run.font.color.rgb = RGBColor(0, 0, 0)
    run._element.rPr.rFonts.set(qn('w:eastAsia'), cn)


def body(text):
    p = doc.add_paragraph()
    pf = p.paragraph_format
    pf.alignment = WD_ALIGN_PARAGRAPH.JUSTIFY
    pf.first_line_indent = Pt(24)
    pf.line_spacing = 1.5
    set_run_font(p.add_run(text), '宋体', 12)
    return p


def heading(level, text):
    p = doc.add_paragraph(style='Heading %d' % level)
    pf = p.paragraph_format
    pf.alignment = WD_ALIGN_PARAGRAPH.LEFT
    pf.first_line_indent = Pt(0)
    pf.space_before = Pt({1: 14, 2: 11, 3: 9}[level])
    pf.space_after = Pt({1: 6, 2: 5, 3: 4}[level])
    pf.keep_with_next = True
    sizes = {1: 16, 2: 14, 3: 12}
    set_run_font(p.add_run(text), '黑体', sizes[level], True)
    return p


def caption(text):
    p = doc.add_paragraph()
    pf = p.paragraph_format
    pf.alignment = WD_ALIGN_PARAGRAPH.CENTER
    pf.first_line_indent = Pt(0)
    pf.space_before = Pt(4)
    pf.space_after = Pt(8)
    pf.line_spacing = 1.0
    set_run_font(p.add_run(text), '宋体', 10.5)


def picture(path, cap, width_cm=14.0):
    p = doc.add_paragraph()
    p.paragraph_format.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.paragraph_format.first_line_indent = Pt(0)
    p.paragraph_format.space_after = Pt(0)
    p.paragraph_format.line_spacing = 1.0
    p.add_run().add_picture(path, width=Cm(width_cm))
    caption(cap)


def shade(cell, color='F2F2F2'):
    tcPr = cell._tc.get_or_add_tcPr()
    shd = OxmlElement('w:shd')
    shd.set(qn('w:val'), 'clear')
    shd.set(qn('w:color'), 'auto')
    shd.set(qn('w:fill'), color)
    tcPr.append(shd)


def table(headers, rows, widths=None, cap=None, font_size=10.5):
    if cap:
        p = doc.add_paragraph()
        p.paragraph_format.alignment = WD_ALIGN_PARAGRAPH.CENTER
        p.paragraph_format.first_line_indent = Pt(0)
        p.paragraph_format.space_after = Pt(4)
        p.paragraph_format.keep_with_next = True
        set_run_font(p.add_run(cap), '宋体', 10.5)
    t = doc.add_table(rows=1, cols=len(headers))
    t.style = 'Table Grid'
    t.alignment = WD_TABLE_ALIGNMENT.CENTER
    t.autofit = True
    hdr = t.rows[0]
    trPr = hdr._tr.get_or_add_trPr()
    trPr.append(OxmlElement('w:tblHeader'))
    trPr.append(OxmlElement('w:cantSplit'))
    for i, h in enumerate(headers):
        c = hdr.cells[i]
        c.text = ''
        p = c.paragraphs[0]
        p.alignment = WD_ALIGN_PARAGRAPH.CENTER
        p.paragraph_format.first_line_indent = Pt(0)
        p.paragraph_format.line_spacing = 1.0
        set_run_font(p.add_run(h), '宋体', font_size, True)
        shade(c)
    for row in rows:
        r = t.add_row()
        r._tr.get_or_add_trPr().append(OxmlElement('w:cantSplit'))
        for i, val in enumerate(row):
            c = r.cells[i]
            c.text = ''
            p = c.paragraphs[0]
            p.paragraph_format.first_line_indent = Pt(0)
            p.paragraph_format.line_spacing = 1.0
            p.alignment = WD_ALIGN_PARAGRAPH.CENTER if i == 0 else WD_ALIGN_PARAGRAPH.LEFT
            set_run_font(p.add_run(str(val)), '宋体', font_size)
    if widths:
        for i, w in enumerate(widths):
            for row in t.rows:
                row.cells[i].width = Cm(w)
    sp = doc.add_paragraph()
    sp.paragraph_format.space_after = Pt(0)
    sp.paragraph_format.line_spacing = 1.0
    set_run_font(sp.add_run(''), '宋体', 6)
    return t


def page_break():
    p = doc.add_paragraph()
    p.add_run().add_break(WD_BREAK.PAGE)


def add_page_number(section):
    p = section.footer.paragraphs[0]
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    run = p.add_run()
    for el, attr in (('w:fldChar', {'w:fldCharType': 'begin'}), ('w:instrText', None), ('w:fldChar', {'w:fldCharType': 'end'})):
        if el == 'w:instrText':
            e = OxmlElement('w:instrText')
            e.set(qn('xml:space'), 'preserve')
            e.text = ' PAGE '
        else:
            e = OxmlElement(el)
            for k, v in attr.items():
                e.set(qn(k), v)
        run._r.append(e)
    set_run_font(run, '宋体', 10.5)


add_page_number(sec)

# ---------- 封面 ----------
for _ in range(5):
    sp = doc.add_paragraph()
    sp.paragraph_format.space_after = Pt(0)

p = doc.add_paragraph()
p.alignment = WD_ALIGN_PARAGRAPH.CENTER
p.paragraph_format.space_after = Pt(18)
set_run_font(p.add_run('lo-bpm 流程平台端到端操作手册'), '黑体', 18, True)

p = doc.add_paragraph()
p.alignment = WD_ALIGN_PARAGRAPH.CENTER
p.paragraph_format.space_after = Pt(12)
set_run_font(p.add_run('全功能验证版（2026-12-24 修订：P2—P10 已修复并复验）'), '楷体', 12)

for line in ('验证范围：系统设置 8 个菜单 + 流程设计器 + 任务中心全链路 + 超时与通知链路',
             '示例场景：HR 系统请假流程（含条件网关、委派、回退、撤回、终止、知会）'):
    p = doc.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.paragraph_format.space_after = Pt(6)
    set_run_font(p.add_run(line), '宋体', 12)

page_break()

# ---------- 目录 ----------
p = doc.add_paragraph()
p.alignment = WD_ALIGN_PARAGRAPH.CENTER
p.paragraph_format.space_after = Pt(12)
set_run_font(p.add_run('目　录'), '黑体', 16, True)

p = doc.add_paragraph()
run = p.add_run()
fld = OxmlElement('w:fldSimple')
fld.set(qn('w:instr'), 'TOC \\o "1-2" \\h \\z \\u')
inner = OxmlElement('w:r')
t = OxmlElement('w:t')
t.text = '右键选择“更新域”生成目录'
inner.append(t)
fld.append(inner)
run._r.append(fld)
set_run_font(run, '宋体', 12)

page_break()

# ---------- 1 文档说明 ----------
heading(1, '1　文档说明')
body('本手册记录 lo-bpm 流程平台一次完整的端到端验证过程，并按照“先配置、再建模、后办理”的实际使用顺序说明每个功能点如何操作。读者可以按章节顺序执行，也可以在需要时单独查阅某一菜单。')
body('验证在一个清空业务数据的环境中完成：数据库只保留 5 个账号（ADMIN、TESTLEADER、ZHANGSAN、LISI、WANGWU）、工作日历和系统注册中的“人力（HR）”系统别，其余业务系统、流程模型、流程实例、通知策略、超时策略、Webhook、Token、Outbox 事件与配置项全部清空后重建。清理前的全库备份文件为 bpm-backup-before-e2e-20261224.sql，需要回到初始状态时可直接导入该备份。')
body('外部依赖使用本地 Mock 服务代替真实外部系统：远程身份接口（用户、角色人员、领导、节点审批人）、人员组织接口目录、统一待办推送与完成通知、Webhook 接收端均由该服务提供，便于在不接入生产系统的情况下验证调用链路是否打通。')

table(['项目', '取值', '说明'],
      [['平台入口', 'http://localhost:5173', '前端（Vite 开发服务）'],
       ['后端接口', 'http://localhost:8889', 'Spring Boot 服务，健康检查 /actuator/health'],
       ['Mock 外部系统', 'http://127.0.0.1:18080', '身份、组织、待办推送、Webhook 模拟端'],
       ['数据库', 'MySQL flowable7', '流程引擎表 act_* 与平台表 bpm_*'],
       ['账号', 'ADMIN / TESTLEADER / ZHANGSAN / LISI / WANGWU', '密码均为 admin'],
       ['示例系统', '系统编码 HR，系统名称 人力', '系统注册 id=6']],
      widths=[3.5, 6.0, 6.5], cap='表1　验证环境与账号')

# ---------- 2 登录与导航 ----------
heading(1, '2　登录与界面导航')
body('打开平台地址后进入登录页，输入用户名与密码登录。未登录或会话超时后再访问任意菜单，都会被重定向回该页面。')
picture(os.path.join(SHOT, '01-login.png'), '图1　登录页')
body('后端另外保留了一条服务端登录路径作为兜底：直接访问 http://localhost:8889/login 会渲染服务端登录页，提交成功后统一重定向到 /home。/home 返回一张 200 的中转页，若配置了 bpm.web.home-url（例如 http://localhost:5173/home），会自动跳转到前端站点；未配置时页面会提示访问前端地址。这条路径曾因历史视图转发返回 500，已在本次修订中修复，详见 8.3 节 P10。')

body('登录后默认进入工作台。左侧为一级导航：工作台、流程定义、流程实例、任务中心、系统设置；任务中心下展开我的发起、我的待办、我的已办、我的待阅、我的已阅，系统设置下展开系统注册、系统接入、消息通知、超时配置、待办推送、人员组织接口、待办代理、参数配置。顶栏右侧显示当前账号与主题切换。')
body('工作台聚合 6 个统计位（我的待办、我的发起、我的已办、运行中实例、超时预警、我的待阅）、业务系统分布、超时节点分布、超时待办 Top 5、近 7 日发起与办结趋势、流程实例 Top 5 以及快捷入口。管理员可打开“查看全局超时待办”开关，把超时口径从“仅本人”切换为全局。')
picture(os.path.join(SHOT, '02-home.png'), '图2　工作台首页（历史截图，当前版本布局一致，本次验证环境该页存在渲染异常，见 8.2 节 P1）')

# ---------- 3 系统设置 ----------
heading(1, '3　系统设置')
body('系统设置是使用平台前的准备区。推荐顺序为：系统注册 → 系统接入 → 参数配置 → 人员组织接口 → 消息通知 → 超时配置 → 待办推送 → 待办代理。前四项决定“系统能否被识别、能否被调用、能否解析人员”，后四项决定“消息怎么发、超时怎么算、待办怎么同步”。')

heading(2, '3.1　系统注册')
body('系统注册维护平台可识别的业务系统清单，数据写入引擎表 act_system，是流程定义、流程实例、通知策略、超时策略里“系统别”下拉框的数据来源。点击“注册系统”填写系统编码与系统名称即可；系统编码一经使用不建议修改，因为流程定义与实例按编码归属。本次验证保留了“演示（Demo）”和“人力（HR）”两条数据。')
picture(os.path.join(E2E, '53-system-categories.png'), '图3　系统注册列表')

heading(2, '3.2　系统接入')
body('系统接入面向外部业务系统调用 BPM 开放接口的场景，数据写入 bpm_system。新增时填写系统编码、名称、联系人，保存后平台生成 appKey 与 appSecret，并据此换取访问令牌。授权范围（scopes）决定该系统能调用哪些接口，例如 flow:read 只能查询、flow:write 才能发起与办理、timeout:write 才能触发超时扫描；IP 白名单用于限制调用来源。')
body('本次为 HR 系统建立的接入记录为：appKey=AK5D36347811B83DAF，授权范围 flow:read、flow:write、timeout:write，令牌有效期 60 分钟，白名单 127.0.0.1。调用方先以 appKey/appSecret 调用 /api/v1/auth/token 换取 Bearer 令牌，再携带令牌访问业务接口；令牌在有效期内可重复使用，无需每次重新获取。')
picture(os.path.join(SHOT, '09-system-access.png'), '图4　系统接入列表')

heading(2, '3.3　消息通知')
body('消息通知按四个页签组织：通知模板、通知策略、通知渠道、发送日志。')
body('通知模板定义消息内容，模板类型固定四类：待办通知、超时提醒、超时升级、超时自动跳过。选择类型后填写标题与正文，正文中可使用流程名称、业务单号、当前节点、处理人等变量。')
body('通知策略决定“哪条消息、在什么范围内、用哪个渠道发”。策略按流程、系统、全局三级作用域生效，优先级为流程 > 系统 > 全局，同一时刻只有一条命中的策略起作用；不配置时走全局默认。策略内不再细分到节点，节点级的差异由超时配置承担。')
body('通知渠道是全局账号配置：邮件填 SMTP 地址、端口、发件账号与授权码；钉钉填机器人 Webhook 与加签密钥。渠道配置一次即对全平台生效，不按系统别区分。')
picture(os.path.join(SHOT, '10-notify.png'), '图5　消息通知页（四个页签）')
body('发送日志记录每次发送的模板、渠道、收件人与结果。本次验证环境没有可用的 SMTP 服务器与钉钉机器人，因此邮件类记录的期望结果是“失败”。P2 修复后，收件人邮箱已能通过“人员组织接口”中的用户查询解析出来（可在 bpm_external_call_log 中看到对 /users/{userId} 的调用），失败原因变为邮件服务器连接失败，说明“解析人 → 组装消息 → 投递”的链路除外部 SMTP 外已全部打通。')

heading(2, '3.4　超时配置')
body('超时配置包含“超时策略”和“工作日历”两个页签。超时策略的粒度可以到节点，作用域优先级为节点 > 流程 > 系统 > 全局：节点级配了就用节点级，没配则向上回溯。策略中设定超时时长（按小时）、提醒间隔、最大提醒次数、是否升级、升级对象以及是否自动跳过；自动跳过只对节点级策略开放，因为跳过动作针对具体任务。')
picture(os.path.join(SHOT, '11-timeout.png'), '图6　超时配置页（超时策略与工作日历）')
body('工作日历用于把“小时”换算成“工作小时”：设置每周工作日的上下班时间、午休区间与节假日、调休日。超时判定读取工作日后可以避免夜间和周末把待办算成超时。')

heading(2, '3.5　待办推送')
body('待办推送把 BPM 的任务事件同步给外部系统（如 OA、门户）。页面顶部是推送配置：作用系统、启用状态、认证方式、超时时间、最大重试、推送地址与完成通知地址；下方是任务事件列表，记录每条 TASK_CREATED / TASK_COMPLETED 事件的投递状态。')
body('事件采用 Outbox 模式：任务产生时先写 bpm_outbox_event，再由分发器异步投递，失败按最大重试次数重投，超过阈值进入 DEAD。页面提供“发布测试事件并推送”“立即分发 Outbox”“刷新监控”三个动作，便于现场排查。本次验证中 HR 的事件均为 SUCCESS，Mock 端收到 /todo/push 与 /todo/complete 请求。')
picture(os.path.join(E2E, '54-todo-push.png'), '图7　待办推送配置与事件列表')

heading(2, '3.6　人员组织接口')
body('人员组织接口用于告诉平台“人员数据向谁查”。接口类型固定五类：用户查询、组织树、用户领导、组织领导、角色人员。每条配置指定系统编码、接口地址、请求方法与认证方式，运行时按系统编码匹配。')
body('本次为 HR 配置了用户查询（/users/{userId}）与角色人员（/roles/{roleId}/users）两条，指向 Mock 服务；流程里的 Role:MANAGER、Role:HRBP 就是通过角色人员接口解析成具体审批人的。')
picture(os.path.join(E2E, '55-identity.png'), '图8　人员组织接口列表')

heading(2, '3.7　待办代理')
body('待办代理用于外部系统提供“委托/代理”关系时，把待办同时呈现给代理人。配置项包括作用域、启用状态、认证方式、超时时间、缓存时间、降级策略与查询地址；降级策略 KEEP_ASSIGNEE 表示外部接口不可用时保持原办理人，不影响流程流转。页面下方为代理查询审计，记录每次外部调用。')
picture(os.path.join(E2E, '56-agent.png'), '图9　待办代理配置与审计')

heading(2, '3.8　参数配置')
body('参数配置存放平台通用开关与阈值，按作用域（全局/系统/流程）分层覆盖。Key 由系统预置，页面只允许从系统支持的 Key 中选择并填值，不再允许随意录入；专项类参数（如通知渠道账号、超时策略、身份接口地址）不在本页维护，而是在对应菜单中配置，避免同一参数两处可改。')
picture(os.path.join(SHOT, '12-config.png'), '图10　参数配置页')

# ---------- 4 流程设计与部署 ----------
heading(1, '4　流程设计与部署')
body('流程定义列表展示所有模型及其部署状态，提供新增、导入、编辑、部署、下线、删除等操作。本次验证的请假流程通过“导入”方式创建：准备一份符合 BPMN 2.0 且带平台扩展属性的 XML 文件，导入后生成模型并可直接部署。')
picture(os.path.join(SHOT, '03-model-manage.png'), '图11　流程定义列表')

body('请假流程的结构为：开始事件 → 发起人提交（处理人 BPM:starter）→ 部门经理审批（Role:MANAGER，并配置知会 USER:LISI）→ 排他网关（days > 3 走 HR 审批，否则直接结束）→ HR 审批（Role:HRBP）→ 结束事件。')
body('处理人表达式是建模的关键：BPM:starter 表示发起人；Role:xxx 表示按角色查人；DEPT:xxx 表示部门；NODE:xxx 表示指定节点处理人；ROLEGRP:xxx 表示角色组；CLAZZ 表示自定义实现类。平台在任务创建后按表达式解析，解析结果写入任务办理人。')
picture(os.path.join(E2E, '40-designer-leave-apply.png'), '图12　流程设计器中的请假流程')

body('需要特别注意建模约定：平台在启动流程时会自动把首个用户任务指派给发起人并立即完成，因此第一个用户任务必须设计成“发起人提交”这类无需审批的节点，真正的审批从第二个节点开始。本次流程 v1（leave_apply:1）与 v2（leave_apply:2）都遵循该约定，v2 在提交弹窗中增加了“下一节点处理人”选择。')

# ---------- 5 端到端办理 ----------
heading(1, '5　请假流程端到端办理')
body('以下按真实操作顺序记录，覆盖发起、提交、条件分支、委派、回退、撤回、终止、知会、已办与流程轨迹。所有操作都在浏览器界面完成，涉及的外部解析由 Mock 服务响应。')

heading(2, '5.1　发起流程')
body('以 ZHANGSAN 登录，进入任务中心 → 我的发起，点击“启动流程”，选择“请假申请”，填写业务单号、请假天数与下一节点处理人后提交。平台生成流程实例并把首节点自动完成，任务流转到部门经理审批。')
picture(os.path.join(E2E, '47-start-dialog.png'), '图13　启动流程弹窗')
body('本次共发起 5 个实例：LEAVE-20261224-001 至 005。001 使用 v1 且首节点即审批，启动后直接结束，用于验证“首节点必须是发起人提交”的约定；002 未指定下一节点处理人，任务无办理人，最终用“终止”关闭；003 请假 2 天，走默认分支直接结束；004 请假 5 天，进入 HR 审批；005 用于回退、撤回与超时验证。')

heading(2, '5.2　提交与条件分支')
body('以 TESTLEADER 登录（部门经理），在我的待办中打开任务，填写审批意见并在“下一节点及处理人”中选择处理人，确认后提交。提交前平台会展示确认信息，列明审批意见与各节点处理人，避免误提交。')
picture(os.path.join(E2E, '41-todo-list.png'), '图14　我的待办')
picture(os.path.join(E2E, '43-submit-dialog-hr-default.png'), '图15　提交弹窗（按节点选择处理人）')
body('实例 003（请假 2 天）提交后，网关条件 days > 3 不成立，走默认分支直接结束；实例 004（请假 5 天）条件成立，进入 HR 审批，并由 Role:HRBP 解析出王五办理。条件表达式在网关的出线上配置，语法为 ${days > 3} 这类 JUEL 表达式，变量来自启动表单。')

heading(2, '5.3　委派')
body('在实例 004 中，TESTLEADER 将任务委派给 WANGWU，WANGWU 办理完成后任务回到 TESTLEADER，由其继续提交。审批历史中可以看到“委派—委派完成”两条意见，流程轨迹图也标出经过的节点。委派不改变流程定义，只改变当前任务的办理人。')

heading(2, '5.4　回退与撤回')
body('TESTLEADER 使用“回退”把实例 005 退回“发起人提交”，任务重新回到 ZHANGSAN 手上；随后 ZHANGSAN 重新提交，任务再次流转到部门经理审批。此时 ZHANGSAN 在“我的发起”中点击“撤回”，填写撤回说明后流程回到发起人节点，当前处理人变回 ZHANGSAN。若流程已在发起人节点，点击撤回会提示“流程当前已在发起人节点，无需撤回”，不会产生脏数据。')
picture(os.path.join(E2E, '49-withdraw-back.png'), '图16　撤回后流程回到发起人提交')

heading(2, '5.5　终止与知会')
body('实例 002 因任务无办理人无法继续，管理员在流程实例页选中该实例后使用“终止实例”关闭流程，实例状态变为已结束。部门经理审批节点配置了知会 USER:LISI，任务到达时 LISI 的“我的待阅”生成一条待阅记录，打开后点击“标记已阅”，记录转入“我的已阅”。')
picture(os.path.join(SHOT, '08-read.png'), '图17　我的待阅')

heading(2, '5.6　已办与流程轨迹')
body('办理过的任务出现在“我的已办”，可查看表单字段、审批意见链与流程轨迹。轨迹页按实际走过的路径高亮节点，点击节点可查看该节点的办理人、时间与意见。')
picture(os.path.join(E2E, '44-my-done.png'), '图18　我的已办')
picture(os.path.join(E2E, '45-done-detail.png'), '图19　已办详情与审批意见')
picture(os.path.join(E2E, '46-trace.png'), '图20　流程轨迹')

# ---------- 6 超时与通知 ----------
heading(1, '6　超时与通知链路')
body('超时判定不依赖定时任务常驻，而是由开放接口触发：定时任务管理中心按分钟或小时调用 POST /api/v1/timeout/scan，平台扫描到期任务并执行提醒、升级、自动跳过。接口需要具备 timeout:write 权限的令牌。')
body('扫描逻辑为：读取 bpm_task_timeout 中状态为 ACTIVE 且 timeout_at 已到期的记录，按超时策略计算当前应执行的动作（第 N 次提醒、升级或自动跳过），执行后写入 bpm_timeout_event 并更新 next_action_at，同时按通知策略发送消息并写入 bpm_notify_log。重复调用是幂等的，未到 next_action_at 的任务不会被重复提醒。')
body('本次把实例 005 当前任务的 timeout_at 调整为过去时间后调用扫描接口三次，返回结果依次为 scanned=1、reminded=1，事件表写入三轮 REMIND 记录；通知日志生成 HR / TIMEOUT_REMIND / EMAIL / FAILED 记录。P2 修复后，收件人邮箱由人员组织接口解析成功（Mock 收到 GET /users/WANGWU 并返回 200），失败原因变为本机没有可用 SMTP 服务器，符合“未配置真实邮件渠道”的预期。')
table(['验证项', '操作', '结果'],
      [['到期扫描', 'POST /api/v1/timeout/scan', 'scanned=1，reminded=1，无异常'],
       ['超时事件', '查询 bpm_timeout_event', 'REMIND 第 1—3 轮，第 2 轮起回填办理人'],
       ['超时通知', '查询 bpm_notify_log', 'TIMEOUT_REMIND / EMAIL / FAILED（已解析收件人，缺 SMTP）'],
       ['待办推送', '查询 bpm_outbox_event', 'HR 的 TASK_CREATED / TASK_COMPLETED 多为 SUCCESS，assignee 已回填'],
       ['权限校验', '使用无 timeout:write 的令牌调用', '返回 403，补授权后通过']],
      widths=[3.0, 6.0, 7.0], cap='表2　超时与通知链路验证结果')

# ---------- 7 首页与实例运维 ----------
heading(1, '7　首页与流程实例运维')
body('流程实例页面向管理员，支持按流程名称、业务单号、提交人、状态筛选，选中单条记录后可查看详情、查看流程轨迹、终止实例、活动任务改派、节点跳转、按节点启动与查看运维审计。')
picture(os.path.join(E2E, '51-procinst-list.png'), '图21　流程实例列表')
picture(os.path.join(E2E, '52-procinst-detail.png'), '图22　流程实例详情')
body('首页的运行中实例、超时预警、业务系统分布与超时节点分布，统计口径与超时配置一致：只有命中超时策略且已到期的任务才计入超时预警，不依赖设计器中的到期日期字段（该字段已从设计器移除）。')

# ---------- 8 验证结论 ----------
heading(1, '8　验证结论与问题清单')

heading(2, '8.1　结论')
body('系统设置 8 个菜单、流程设计器、任务中心五个列表、流程实例运维与超时通知链路均已走通。请假流程在 v1 与 v2 两个版本上完成 5 个实例的全生命周期验证，覆盖条件分支、委派、回退、撤回、终止、知会与已阅，审批意见与流程轨迹记录完整。外部依赖通过 Mock 服务验证了身份解析、人员组织查询、待办推送与 Webhook 调用，请求与响应可在 Mock 日志中核对。')
body('本次验证暴露的问题已按要求全部处理：P2—P9 完成代码修改、编译、重启后端并逐项实测复验；P10（登录后跳转 500）在本次修订中一并修复。P1（首页在本机内置浏览器中像素为空）因浏览器自动化工具持续不可用、无法复现与定位，未做修改，保留在问题清单中待常规浏览器复核。')
body('复验完成后，系统具备“外部系统注册 → 接入授权 → 流程建模部署 → 实例办理 → 超时与通知 → 待办同步”的完整可用链路；剩余阻塞项只有两处属于环境或既有设计：本机无可用 SMTP 服务器，以及通过开放接口纯 API 起流程时首个用户任务的办理人需要业务侧在启动参数中显式指定。')

heading(2, '8.2　问题清单与处理结果')
table(['编号', '级别', '问题描述', '处理结果'],
      [['P1', '高', '工作台首页在本机内置浏览器中内容区不渲染（DOM 与接口均正常，深浅色主题均可复现）', '未修复：浏览器自动化工具持续报窗口绑定超时，无法复现与定位；建议用常规浏览器复核'],
       ['P2', '中', '通知收件人邮箱解析未调用已配置的人员组织接口，直接返回“无法解析收件人邮箱”', '已修复：邮件渠道改为先走人员组织接口 USER_LOOKUP，失败再回退身份 SPI'],
       ['P3', '中', '任务创建时办理人尚未写入，导致待办通知被跳过、超时事件 target_user 为空、待办推送 assignee 为 null', '已修复：新增办理人同步组件，setAssignee 后回写超时表并补发待办事件'],
       ['P4', '中', '设计器部署未把系统别写入流程定义 category 与元数据表', '已修复：两条部署路径统一写 category 与 ACTIVE 元数据，旧版本置 SUPERSEDED'],
       ['P5', '低', '终止流程后 bpm_task_timeout 仍为 ACTIVE，未级联取消', '已修复：终止实例时级联置为 CANCELLED'],
       ['P6', '低', '提交、回退等操作仍触发遗留 OAClient 请求', '已修复：删除 OAClient 及 7 处调用，改由配置化的本地查询实现'],
       ['P7', '低', '遗留 NotifyClient 查询不存在的表 ACT_CU_NOTIFIER_PROC，每次提交抛 SQL 异常', '已修复：删除 NotifyClient 及其调用，超时执行改走统一扫描服务'],
       ['P8', '低', '流程实例列表列宽过窄导致文字竖排；系统注册表格操作列需横向拖动', '已修复：列定宽 + 省略号提示 + 横向滚动，操作列固定右侧'],
       ['P9', '低', '审批历史委派意见重复；系统接入 IP 白名单显示为“-”；通知策略占位符为英文', '已修复：历史意见去重、补齐 ipWhitelist 字段、全站中文语言包与中文占位符'],
       ['P10', '高', 'POST /login 成功返回 302 到 /home，服务端已无该视图，返回 500（Circular view path）', '已修复：移除遗留视图转发，/home 返回 200 中转页；同时清理遗留全局异常兜底与 5 个失效页面模板']],
      widths=[1.1, 1.1, 7.6, 6.2], cap='表3　问题清单与处理结果', font_size=9.5)

body('P1 与 P2 是本次最影响可用性的两项：P2 已修复，邮件通知现在能定位到具体收件人，剩余失败仅因本机没有 SMTP；P1 属于前端渲染异常，接口 /api/home/summary 返回 200 且节点齐全，问题不在数据侧。')

heading(2, '8.3　修复复验记录')
body('复验方式：修改代码后在 bpm-api 目录执行 mvn -DskipTests -o package 重新打包，重启后端（健康检查 /actuator/health 返回 UP）后用真实接口与数据库记录逐项核对，前端执行 npm run build 通过（3897 个模块）。各项证据如下。')
table(['编号', '复验动作', '复验结果'],
      [['P2', '触发超时提醒后查 bpm_external_call_log 与 bpm_notify_log', '出现 IDENTITY_IFACE GET /users/WANGWU 200；通知失败原因改为邮件服务器连接失败，邮箱已解析'],
       ['P3', '运维改派任务后查 bpm_task_timeout、bpm_outbox_event 与 Mock 日志', '超时表 assignee=WANGWU；幂等键 todo:TASK_CREATED 的事件 SUCCESS，payload 含 assignee；Mock 收到含办理人的推送'],
       ['P4', '新建模型并部署后查 act_re_procdef 与 bpm_process_definition_meta', 'category_=HR，元数据新增 HR / 流程 key / v1 / ACTIVE 记录'],
       ['P5', '终止实例后查 bpm_task_timeout', '该实例任务由 ACTIVE 变为 CANCELLED'],
       ['P6/P7', '提交、回退、超时扫描后查运行日志', '无 8099 连接错误、无 ACT_CU_NOTIFIER 异常；工程内已无 OAClient/NotifyClient/OAApiVo 引用'],
       ['P8', '打开流程实例列表与系统注册列表', '列宽正常、文字不再竖排，操作列固定可见'],
       ['P9', '查审批历史、系统接入接口、通知策略抽屉', '委派意见单条；接口返回 ipWhitelist；占位符与日期组件均为中文'],
       ['P10', 'POST /login 并跟随重定向', '最终 /home 返回 200 页面（此前 500）；登录后 /api/models 仍返回 200，会话正常']],
      widths=[1.4, 6.2, 8.4], cap='表4　P2—P10 复验证据', font_size=9.5)

body('遗留说明：P10 修复后，后端不再承担页面渲染职责，/home 只作为登录中转页存在；生产部署建议把 bpm.web.home-url 指向前端站点首页，或直接由网关把根路径交给前端。此次同时删除了遗留的全局 ExceptionController——它会把所有异常包装成 200 文本响应，并让 500 错误页自身再次进入视图转发死循环，删除后异常统一由 Spring Boot 默认错误处理返回标准状态码与 JSON。')

# ---------- 附录 ----------
heading(1, '附录A　测试数据')
table(['实例', '业务单号', '请假天数', '路径', '结果'],
      [['57510', 'LEAVE-20261224-001', '—', 'v1，首节点即审批', '启动后直接结束'],
       ['57541', 'LEAVE-20261224-002', '—', 'v2，未指定下一处理人', '任务无办理人，管理员终止'],
       ['57558', 'LEAVE-20261224-003', '2', 'v2，默认分支', '部门经理审批后结束'],
       ['57595', 'LEAVE-20261224-004', '5', 'v2，days > 3', '委派、HR 审批后结束'],
       ['57655', 'LEAVE-20261224-005', '2', 'v2，回退 + 撤回 + 超时', '当前在发起人提交，已产生 3 轮超时提醒']],
      widths=[2.0, 4.6, 2.2, 4.4, 4.0], cap='表5　验证实例一览', font_size=9.5)

heading(1, '附录B　环境准备与数据恢复')
body('启动顺序为：MySQL → 后端 bpm-api（需设置 DB_USERNAME、DB_PASSWORD 环境变量，默认端口 8889）→ 前端 bpm-vue3（npm run dev，默认端口 5173）→ Mock 外部系统（python mock_server.py，端口 18080）。后端健康检查为 GET /actuator/health，返回 UP 即可登录。')
body('可选配置 bpm.web.home-url（如 http://localhost:5173/home）：配置后访问后端根路径或 /home 会自动跳转到前端站点，未配置时返回提示页。生产部署通常由网关把前端根路径交给静态站点，该配置可留空。')
body('若需重新跑一遍验证，先执行导出的全库备份恢复，再按第 3 章顺序配置系统注册、系统接入、人员组织接口、消息通知与超时策略，然后导入请假流程 BPMN 并部署，最后按第 5 章办理。清理与重建只影响业务数据，账号与工作日历保留。')

doc.save(OUT)
print('saved:', OUT)