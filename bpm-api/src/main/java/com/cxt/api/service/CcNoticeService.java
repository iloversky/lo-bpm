package com.cxt.api.service;

import com.cxt.api.support.CcTaskContext;

/**
 * 知会生成服务（U-15c）。
 *
 * <p>TASK_CREATED 钩子调用：按「流程定义 + 节点 id」从该版本的 BPMN 读取节点知会配置
 * （不落配置表，与任务派遣同思路——节点属性运行时解析），解析出接收人后写入阅读记录表。约定：</p>
 * <ul>
 *   <li>不给自己发待阅（接收人 = 当前办理人时跳过）；</li>
 *   <li>同一实例同一节点对同一人只生成一条（回退重走不重复打扰）；</li>
 *   <li>解析不到用户只记日志跳过，<b>绝不抛出异常阻断流程</b>。</li>
 * </ul>
 *
 * @author WorkBuddy
 * @date 2026-12-19
 */
public interface CcNoticeService {

    /**
     * 按流程定义上的节点知会配置，为一次任务创建生成待阅记录。
     *
     * @param context 任务创建上下文（流程定义 id/key、节点、实例、办理人、变量读取器）
     * @return 实际新增的阅读记录条数（无配置或全部跳过时返回 0）
     */
    int notifyOnTaskCreated(CcTaskContext context);
}
