package com.swaploop.user;

import org.apache.ibatis.annotations.*;

@Mapper
interface UserMapper {
    record User(String id, String username, String nickname) {}

    @Insert("INSERT INTO sys_user(username,nickname,password_hash) VALUES(#{name},#{nickname},#{hash})")
    void create(String name, String nickname, String hash);

    @Select("SELECT password_hash FROM sys_user WHERE username=#{name}")
    String hash(String name);

    @Select("SELECT id,username,nickname FROM sys_user WHERE username=#{name}")
    User byName(String name);

    @Select("SELECT id,username,nickname FROM sys_user WHERE id=#{id}")
    User byId(long id);
}
