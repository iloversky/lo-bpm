package com.cxt.vo;

/**
 * 新版设计器字典下拉选项（value / label）。
 *
 * @author WorkBuddy
 * @date 2026-12-19
 */
public class DesignerOptionVo {

    /** 选项值 */
    private String value;

    /** 选项展示文案 */
    private String label;

    public DesignerOptionVo() {
    }

    public DesignerOptionVo(String value, String label) {
        this.value = value;
        this.label = label;
    }

    public String getValue() {
        return value;
    }

    public void setValue(String value) {
        this.value = value;
    }

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
    }
}