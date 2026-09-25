package com.example.logindemo.controller.dto;

import com.example.logindemo.model.CrossSiteRedirectDirective;

public class FetchResultResponse {

    private CrossSiteRedirectDirective crossSiteRedirectDirective;

    public FetchResultResponse() {
    }

    public CrossSiteRedirectDirective getCrossSiteRedirectDirective() {
        return crossSiteRedirectDirective;
    }

    public void setCrossSiteRedirectDirective(CrossSiteRedirectDirective crossSiteRedirectDirective) {
        this.crossSiteRedirectDirective = crossSiteRedirectDirective;
    }
}
