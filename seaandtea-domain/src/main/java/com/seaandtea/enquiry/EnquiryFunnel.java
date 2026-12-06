package com.seaandtea.enquiry;

public interface EnquiryFunnel {
    long pending();

    long replied();

    long arranged();

    long completed();

    long notProceeding();

    long openReports();
}
