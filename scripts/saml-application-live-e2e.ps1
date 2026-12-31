#requires -Version 5.1
<#
.SYNOPSIS
    Runs the identity-hub SAML application plugin against login-boot-sample.

.DESCRIPTION
    Drives both flows with real HTTP requests:
    - SP initiated: sample -> identity-hub AuthnRequest -> login -> SAMLResponse -> sample ACS
    - IdP initiated: identity-hub direct entry -> unsolicited SAMLResponse -> sample ACS

    identity-hub (9001) and login-boot-sample (8081) must already be running.
    Password login requires Node.js and frontend dependencies (npm install in frontend/) for the SM2 helper script.
#>
[CmdletBinding()]
param(
    [string]$IdentityHubBaseUrl = "http://localhost:9001",
    [string]$SampleBaseUrl = "http://localhost:8081",
    [string]$Username = "admin",
    [string]$Password = $env:IH_SAML_E2E_PASSWORD,
    [string]$SpEntityId = "identity-hub-saml-sp",
    [string]$RegistrationId = "identity-hub-saml"
)

$ErrorActionPreference = "Stop"

if ([string]::IsNullOrWhiteSpace($Password)) {
    $Password = "admin123"
}

function New-WebSession {
    return New-Object Microsoft.PowerShell.Commands.WebRequestSession
}

function Get-CookieValue {
    param($Session, [string]$BaseUrl, [string]$Name)
    $cookie = $Session.Cookies.GetCookies([uri]$BaseUrl)[$Name]
    if ($null -eq $cookie) { return $null }
    return $cookie.Value
}

function Invoke-JsonPost {
    param([string]$Uri, $Body, $Session)
    $json = $Body | ConvertTo-Json -Depth 8 -Compress
    return Invoke-RestMethod -Uri $Uri -Method Post -ContentType "application/json" -Body $json -WebSession $Session
}

function ConvertTo-EncryptedLoginCredential {
    param($KeyInfo, [string]$TraceId, [string]$LoginUsername, [string]$LoginPassword)
    $node = Get-Command node -ErrorAction SilentlyContinue
    if ($null -eq $node) {
        throw "node is required to encrypt login credentials; install Node.js and run npm install in frontend/"
    }
    $helper = Join-Path (Split-Path -Parent $PSScriptRoot) "frontend/scripts/encrypt-login-credential.mjs"
    if (-not (Test-Path $helper)) {
        throw "frontend login encryption helper not found: $helper"
    }
    $inputJson = @{
        payload = @{
            traceId = $TraceId
            username = $LoginUsername
            password = $LoginPassword
        }
        keyInfo = @{
            keyName = $KeyInfo.keyName
            keyId = $KeyInfo.keyId
            algorithm = $KeyInfo.algorithm
            publicKey = $KeyInfo.publicKey
        }
    } | ConvertTo-Json -Depth 6 -Compress
    $output = $inputJson | & $node.Source $helper
    if ($LASTEXITCODE -ne 0) {
        throw "frontend login encryption helper failed with exit code $LASTEXITCODE"
    }
    return ($output | Out-String).Trim()
}

function Invoke-NoRedirect {
    param(
        [string]$Uri,
        [string]$Method = "GET",
        [string]$Body = $null,
        [string]$ContentType = "application/x-www-form-urlencoded",
        $Session
    )
    Write-Verbose "SAML e2e HTTP $Method $Uri body=$(if ($null -eq $Body) { 0 } else { $Body.Length })"
    $request = [System.Net.HttpWebRequest]::Create($Uri)
    $request.Method = $Method
    $request.AllowAutoRedirect = $false
    $request.Timeout = 30000
    if ($null -ne $Session) {
        $request.CookieContainer = $Session.Cookies
    }
    if (-not [string]::IsNullOrEmpty($Body)) {
        $bytes = [System.Text.Encoding]::UTF8.GetBytes($Body)
        $request.ContentType = $ContentType
        $request.ContentLength = $bytes.Length
        $stream = $request.GetRequestStream()
        $stream.Write($bytes, 0, $bytes.Length)
        $stream.Close()
    }

    try {
        $response = $request.GetResponse()
    } catch [System.Net.WebException] {
        $response = $_.Exception.Response
        if ($null -eq $response) { throw }
    }

    $status = [int]$response.StatusCode
    $location = $response.Headers["Location"]
    $reader = New-Object System.IO.StreamReader($response.GetResponseStream())
    $content = $reader.ReadToEnd()
    $reader.Close()
    $response.Close()

    return [pscustomobject]@{
        Status = $status
        Location = $location
        Content = $content
    }
}

function Get-FormValue {
    param([string]$Html, [string]$Name)
    $match = [regex]::Match($Html, "name=""$Name"" value=""([^""]*)""")
    if (-not $match.Success) { return $null }
    return [System.Net.WebUtility]::HtmlDecode($match.Groups[1].Value)
}

function Get-FormAction {
    param([string]$Html)
    $match = [regex]::Match($Html, '<form[^>]*action="([^"]+)"')
    if (-not $match.Success) { return $null }
    return [System.Net.WebUtility]::HtmlDecode($match.Groups[1].Value)
}

function Assert-Username {
    param($Session, [string]$Expected)
    $me = Invoke-RestMethod -Uri "$SampleBaseUrl/api/me" -Method Get -WebSession $Session
    if ($me.success -ne $true -or $me.data.username -ne $Expected) {
        throw "sample /api/me returned unexpected payload: $($me | ConvertTo-Json -Depth 8 -Compress)"
    }
}

function Complete-IdentityHubLogin {
    param([string]$LoginStateId, $Session)

    Invoke-RestMethod -Uri "$IdentityHubBaseUrl/api/open/v2.0/public/portal/user/index" -WebSession $Session | Out-Null
    Invoke-RestMethod -Uri "$IdentityHubBaseUrl/api/open/v2.0/public/login/list_first_authns?loginStateId=$([uri]::EscapeDataString($LoginStateId))" -WebSession $Session | Out-Null

    $begin = Invoke-RestMethod -Uri "$IdentityHubBaseUrl/api/open/v2.0/public/login/begin_first_auth?loginStateId=$([uri]::EscapeDataString($LoginStateId))&authenticationPluginInstanceId=password" -WebSession $Session
    $traceId = $begin.data.traceId
    if (-not $traceId) { throw "begin_first_auth did not return traceId" }

    $csrf = Get-CookieValue $Session $IdentityHubBaseUrl "idaas_csrf_token"
    if (-not $csrf) { throw "identity-hub did not issue a CSRF cookie" }
    $keyResponse = Invoke-RestMethod -Uri "$IdentityHubBaseUrl/api/open/v2.0/public/login/credential-key" -Method Get -WebSession $Session
    if ($null -eq $keyResponse -or $keyResponse.success -ne $true -or $null -eq $keyResponse.data) {
        throw "failed to fetch login credential public key: $($keyResponse.code)"
    }
    $encryptedCredential = ConvertTo-EncryptedLoginCredential -KeyInfo $keyResponse.data -TraceId $traceId -LoginUsername $Username -LoginPassword $Password
    $validate = Invoke-JsonPost "$IdentityHubBaseUrl/api/bff/v2.0/public/authenticate/password/authenticate?__csrf_token=$([uri]::EscapeDataString($csrf))" @{
        traceId = $traceId
        credential = @{ type = "password"; values = @{ encryptedCredential = $encryptedCredential } }
    } $Session
    if ($validate.success -ne $true) { throw "password authentication failed: $($validate.code)" }

    $csrf = Get-CookieValue $Session $IdentityHubBaseUrl "idaas_csrf_token"
    if (-not $csrf) { throw "identity-hub did not issue a CSRF cookie" }

    $finish = Invoke-JsonPost "$IdentityHubBaseUrl/api/open/v2.0/public/login/finish_first_auth?__csrf_token=$([uri]::EscapeDataString($csrf))" @{
        loginStateId = $LoginStateId
        traceId = $traceId
    } $Session
    if ($finish.data.currentSteps.stage -ne "LOGIN_COMPLETE") {
        throw "finish_first_auth returned stage '$($finish.data.currentSteps.stage)'"
    }

    $csrf = Get-CookieValue $Session $IdentityHubBaseUrl "idaas_csrf_token"
    $fetch = Invoke-JsonPost "$IdentityHubBaseUrl/api/open/v2.0/public/login/fetch_result?__csrf_token=$([uri]::EscapeDataString($csrf))" @{
        loginStateId = $LoginStateId
    } $Session
    $csrd = $fetch.data.crossSiteRedirectDirective
    if ($null -eq $csrd -or $csrd.method -ne "POST") {
        throw "fetch_result did not return a POST crossSiteRedirectDirective"
    }

    $fields = @{}
    foreach ($parameter in $csrd.postParameters) {
        $fields[$parameter.key] = $parameter.value
    }
    $samlResponse = $fields["SAMLResponse"]
    if (-not $samlResponse) { throw "CSRD did not contain SAMLResponse" }

    $body = "SAMLResponse=" + [uri]::EscapeDataString($samlResponse)
    if ($fields.ContainsKey("RelayState") -and $fields["RelayState"]) {
        $body += "&RelayState=" + [uri]::EscapeDataString($fields["RelayState"])
    }
    $callback = Invoke-NoRedirect -Uri $csrd.action -Method "POST" -Body $body -Session $Session
    if ($callback.Status -ne 302) {
        throw "sample ACS returned HTTP $($callback.Status), expected 302"
    }
}

try {
    $metadata = Invoke-WebRequest -Uri "$IdentityHubBaseUrl/application/saml/metadata" -UseBasicParsing
    if ($metadata.Content -notmatch "identity-hub-saml-sp" -and $metadata.Content -notmatch "application/saml/metadata") {
        throw "identity-hub metadata does not look like the SAML IdP metadata"
    }
} catch {
    throw "identity-hub is not reachable or metadata is unavailable at $IdentityHubBaseUrl. $($_.Exception.Message)"
}

Write-Host "Running SP-initiated SAML flow..."
$browser = New-WebSession
$spStart = Invoke-NoRedirect -Uri "$SampleBaseUrl/saml2/authenticate/$RegistrationId" -Session $browser
if (-not $spStart.Location) {
    throw "sample SAML entry did not redirect to identity-hub (HTTP $($spStart.Status))"
}

$idpRequest = Invoke-NoRedirect -Uri $spStart.Location -Session $browser
if ($idpRequest.Status -ne 302 -or -not $idpRequest.Location) {
    throw "identity-hub SAML authorize did not redirect to the login page (HTTP $($idpRequest.Status))"
}
$loginStateMatch = [regex]::Match($idpRequest.Location, "loginStateId=(LS_[^&]*)")
if (-not $loginStateMatch.Success) {
    throw "identity-hub SAML authorize redirect did not contain loginStateId: $($idpRequest.Location)"
}
$loginStateId = $loginStateMatch.Groups[1].Value
Complete-IdentityHubLogin -LoginStateId $loginStateId -Session $browser
Assert-Username -Session $browser -Expected $Username
Write-Host "SP-initiated flow passed: /api/me = $Username"

Write-Host "Running IdP-initiated SAML flow..."
$sampleBrowser = New-WebSession
$idpInit = Invoke-NoRedirect -Uri "$IdentityHubBaseUrl/application/saml/authorize?sp=$([uri]::EscapeDataString($SpEntityId))" -Session $browser
if ($idpInit.Status -ne 200) {
    throw "IdP-initiated entry returned HTTP $($idpInit.Status), expected auto-post HTML"
}
$acsUrl = Get-FormAction $idpInit.Content
$samlResponse = Get-FormValue $idpInit.Content "SAMLResponse"
$relayState = Get-FormValue $idpInit.Content "RelayState"
if (-not $acsUrl -or -not $samlResponse) {
    throw "IdP-initiated response did not contain an auto-post SAMLResponse form"
}
$body = "SAMLResponse=" + [uri]::EscapeDataString($samlResponse)
if ($relayState) {
    $body += "&RelayState=" + [uri]::EscapeDataString($relayState)
}
$callback = Invoke-NoRedirect -Uri $acsUrl -Method "POST" -Body $body -Session $sampleBrowser
if ($callback.Status -ne 302) {
    throw "sample ACS returned HTTP $($callback.Status) for IdP-initiated response, expected 302"
}
Assert-Username -Session $sampleBrowser -Expected $Username
Write-Host "IdP-initiated flow passed: /api/me = $Username"

Write-Host ""
Write-Host "SAML application live e2e passed"
