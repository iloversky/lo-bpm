package com.cxt.vo;

public class EkpToDoParam {

    /**
     * 待办来源：标识待办来源的系统
     * 注：未设置该参数的情况下，无法识别待办的来源，待办来源将默认为当前提供服务的系统
     * 建议第三方系统调用接口时设置该参数，以便当前提供服务的系统能够区分待办的来源
     * 可为空
     */
    private String appName;
    /**
     * 模块名：标识待办来源的模块
     * 不允许为空
     */
    private String modelName;
    /**
     * 待办唯一标识：标识待办在原系统唯一标识
     * 不允许为空
     */
    private String modelId;
    /**
     * 标题：待办标题
     * 不允许为空
     */
    private String subject;
    /**
     * 链接：对应待办的链接地址(全路径)
     * 不允许为空
     */
    private String link;
    /**
     * 移动端链接：对应待办的链接地址(全路径)
     * 不允许为空
     */
    private String mobileLink;
    /**
     * pad端链接：对应待办的链接地址(全路径)
     * 不允许为空
     */
    private String padLink;
    /**
     * 待办类型：
     * 1:表示审批类待办（待办）
     * 2:表示为通知类待办 （待阅）
     * 不允许为空
     */
    private String type;
    /**
     * 关键字：待办关键字，用于区分同一文档下不同类型待办
     * 如:会议文档的抄送待办和与会人参加待办属于同一文档的不同类型的待办。
     * 可为空
     */
    private String key;
    /**
     * 参数1：待办附加标识。功能同"关键字"，辅助区分不同类型的待办
     * 可为空
     */
    private String param1;
    /**
     * 参数2：待办附加标识。功能同"关键字"，辅助区分不同类型的待办
     * 可为空
     */
    private String param2;
    /**
     * 待办所属对象：待办对应接收人，数据格式为JSON
     * 不允许为空
     */
    private EkpToDoOrg targets;
    /**
     * 创建时间：格式为:yyyy-MM-dd HH:mm:ss
     * 不允许为空
     */
    private String createTime;
    /**
     * 待办创建者：待办的创建者。数据格式为JSON
     * 可为空
     */
    private EkpToDoOrg docCreator;
    /**
     * 待办优先级：待办优先级。如：按紧急（1）、急（2）、一般（3）。
     * 可为空
     */
    private String level;
    /**
     * 消息内容扩展：数据格式为JSON
     * 可为空
     */
    private String extendContent;
    /**
     * 扩展参数：备用参数，方便以后参数的扩展。数据格式为JSON，格式如：{key1:value1,key2:value2}。
     * 可为空
     */
    private String others;
    
	public String getAppName() {
		return appName;
	}
	public void setAppName(String appName) {
		this.appName = appName;
	}
	public String getModelName() {
		return modelName;
	}
	public void setModelName(String modelName) {
		this.modelName = modelName;
	}
	public String getModelId() {
		return modelId;
	}
	public void setModelId(String modelId) {
		this.modelId = modelId;
	}
	public String getSubject() {
		return subject;
	}
	public void setSubject(String subject) {
		this.subject = subject;
	}
	public String getLink() {
		return link;
	}
	public void setLink(String link) {
		this.link = link;
	}
	public String getMobileLink() {
		return mobileLink;
	}
	public void setMobileLink(String mobileLink) {
		this.mobileLink = mobileLink;
	}
	public String getPadLink() {
		return padLink;
	}
	public void setPadLink(String padLink) {
		this.padLink = padLink;
	}
	public String getType() {
		return type;
	}
	public void setType(String type) {
		this.type = type;
	}
	public String getKey() {
		return key;
	}
	public void setKey(String key) {
		this.key = key;
	}
	public String getParam1() {
		return param1;
	}
	public void setParam1(String param1) {
		this.param1 = param1;
	}
	public String getParam2() {
		return param2;
	}
	public void setParam2(String param2) {
		this.param2 = param2;
	}
	public EkpToDoOrg getTargets() {
		return targets;
	}
	public void setTargets(EkpToDoOrg targets) {
		this.targets = targets;
	}
	public String getCreateTime() {
		return createTime;
	}
	public void setCreateTime(String createTime) {
		this.createTime = createTime;
	}
	public EkpToDoOrg getDocCreator() {
		return docCreator;
	}
	public void setDocCreator(EkpToDoOrg docCreator) {
		this.docCreator = docCreator;
	}
	public String getLevel() {
		return level;
	}
	public void setLevel(String level) {
		this.level = level;
	}
	public String getExtendContent() {
		return extendContent;
	}
	public void setExtendContent(String extendContent) {
		this.extendContent = extendContent;
	}
	public String getOthers() {
		return others;
	}
	public void setOthers(String others) {
		this.others = others;
	}
    
}
