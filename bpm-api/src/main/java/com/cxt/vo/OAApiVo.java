package com.cxt.vo;

import java.util.Date;

public class OAApiVo {

    private String fdPersonNo;

    private Date fdDate;

    public OAApiVo() {
    }

    public OAApiVo(String fdPersonNo) {
        this.fdPersonNo = fdPersonNo;
    }

    public String getFdPersonNo() {
        return fdPersonNo;
    }

    public void setFdPersonNo(String fdPersonNo) {
        this.fdPersonNo = fdPersonNo;
    }

    public Date getFdDate() {
        return fdDate;
    }

    public void setFdDate(Date fdDate) {
        this.fdDate = fdDate;
    }
}
