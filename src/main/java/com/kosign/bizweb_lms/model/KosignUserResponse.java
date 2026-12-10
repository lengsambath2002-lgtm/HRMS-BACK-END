package com.kosign.bizweb_lms.model;

import lombok.Data;

import java.util.List;
@Data
public class KosignUserResponse {
    private String message;
    private Payload payload;
    private String date;

    @Data
    public static class Payload {
        private String msg;
        private String size;
        private List<KosignUserDTO> user;
    }
}
