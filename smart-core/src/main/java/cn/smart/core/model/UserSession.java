package cn.smart.core.model;

import lombok.Data;

import java.util.List;


@Data
public class UserSession {
    private Integer id;
    private String tel;
    private String nickName;
    private List<String> roles;
    private List<String> permissions;
}
