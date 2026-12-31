package com.tapforme.assistant;

/** One of mom's favourite video-call contacts. */
public class Contact {
    public String id;
    public String nickname;
    public String wechatName;
    public String photoUri;

    public Contact() {}

    public Contact(String id, String nickname, String wechatName, String photoUri) {
        this.id = id;
        this.nickname = nickname;
        this.wechatName = wechatName;
        this.photoUri = photoUri == null ? "" : photoUri;
    }
}
