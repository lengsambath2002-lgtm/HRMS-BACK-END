package com.lsb.hrms.checkin.model;

import lombok.Data;

@Data
public class LocationRequest {
    Double latitude;
    Double longitude;
    String os;
}
