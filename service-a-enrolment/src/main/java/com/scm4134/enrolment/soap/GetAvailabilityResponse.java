package com.scm4134.enrolment.soap;

import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlRootElement;
import jakarta.xml.bind.annotation.XmlType;

@XmlRootElement(name = "GetAvailabilityResponse")
@XmlAccessorType(XmlAccessType.FIELD)
@XmlType(propOrder = {"resourceId", "remainingCapacity"})
public class GetAvailabilityResponse {

    private String resourceId;
    private int remainingCapacity;

    public String getResourceId() {
        return resourceId;
    }

    public void setResourceId(String resourceId) {
        this.resourceId = resourceId;
    }

    public int getRemainingCapacity() {
        return remainingCapacity;
    }

    public void setRemainingCapacity(int remainingCapacity) {
        this.remainingCapacity = remainingCapacity;
    }
}