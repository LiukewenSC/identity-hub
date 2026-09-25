package com.example.logindemo.model;

import java.util.List;

public class SpCodePayload {

    private String spRedirectUrl;
    private String applicationId;
    private String httpMethod;
    private List<KeyValue> parameters;
    private List<KeyValue> postParameters;

    public SpCodePayload() {
    }

    public String getSpRedirectUrl() {
        return spRedirectUrl;
    }

    public void setSpRedirectUrl(String spRedirectUrl) {
        this.spRedirectUrl = spRedirectUrl;
    }

    public String getApplicationId() {
        return applicationId;
    }

    public void setApplicationId(String applicationId) {
        this.applicationId = applicationId;
    }

    public String getHttpMethod() {
        return httpMethod;
    }

    public void setHttpMethod(String httpMethod) {
        this.httpMethod = httpMethod;
    }

    public List<KeyValue> getParameters() {
        return parameters;
    }

    public void setParameters(List<KeyValue> parameters) {
        this.parameters = parameters;
    }

    public List<KeyValue> getPostParameters() {
        return postParameters;
    }

    public void setPostParameters(List<KeyValue> postParameters) {
        this.postParameters = postParameters;
    }
}
