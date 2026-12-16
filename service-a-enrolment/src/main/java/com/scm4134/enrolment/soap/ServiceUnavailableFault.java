package com.scm4134.enrolment.soap;

import org.springframework.ws.soap.server.endpoint.annotation.FaultCode;
import org.springframework.ws.soap.server.endpoint.annotation.SoapFault;

@SoapFault(faultCode = FaultCode.SERVER)
public class ServiceUnavailableFault extends RuntimeException {

    public ServiceUnavailableFault(String message) {
        super(message);
    }
}