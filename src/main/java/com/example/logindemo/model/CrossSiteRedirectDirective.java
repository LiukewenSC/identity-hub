package com.example.logindemo.model;

import java.util.List;

public class CrossSiteRedirectDirective {

    private String action;
    private String method;
    private List<KeyValue> parameters;
    private List<KeyValue> postParameters;

    public CrossSiteRedirectDirective() {
    }

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = action;
    }

    public String getMethod() {
        return method;
    }

    public void setMethod(String method) {
        this.method = method;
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
