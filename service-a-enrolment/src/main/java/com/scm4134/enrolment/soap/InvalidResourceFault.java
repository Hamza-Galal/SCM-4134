package com.scm4134.enrolment.soap;

import org.springframework.ws.soap.server.endpoint.annotation.FaultCode;
import org.springframework.ws.soap.server.endpoint.annotation.SoapFault;

@SoapFault(faultCode = FaultCode.CLIENT)
public class InvalidResourceFault extends RuntimeException {

    public InvalidResourceFault(String message) {
        super(message);
    }
}