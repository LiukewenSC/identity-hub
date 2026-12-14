#requires -Version 5.1
<#
.SYNOPSIS
    Runs the identity-hub SAML SP-initiated login against kw-idp-simple.

.DESCRIPTION
    Optionally prepares the kw-idp-simple SAML application and the identity-hub
    authentication_plugin_instance row, then drives the complete flow:
    init_login_state -> list_first_authns -> begin_first_auth -> IdP login ->
    SAMLResponse callback -> finish_first_auth -> fetch_result.

    The identity-hub and kw-idp-simple servers must already be running.
#>
[CmdletBinding()]
param(
    [string]$IdentityHubBaseUrl = "http://localhost:9001",
    [string]$IdpBaseUrl = "http://localhost:9010",
    [string]$IdpAdminUser = "admin",
    [string]$IdpAdminPassword = "admin123",
    [string]$IdentityHubDatabase = "identity_hub",
    [string]$MySqlHost = "127.0.0.1",
    [int]$MySqlPort = 3306,
    [string]$MySqlExe = "mysql",
    [string]$MySqlUser = $env:IDENTITY_HUB_DB_USERNAME,
    [string]$MySqlPassword = $env:IDENTITY_HUB_DB_PASSWORD,
    [switch]$SkipSetup,
    [switch]$FreshIdpSession
)

$ErrorActionPreference = "Stop"
if ([string]::IsNullOrWhiteSpace($MySqlUser)) {
    $MySqlUser = "root"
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

function Ensure-IdpSamlApplication {
    param($IdpSession, [string]$AcsUrl)
    $clients = (Invoke-RestMethod -Uri "$IdpBaseUrl/api/clients" -WebSession $IdpSession).data
    $app = $clients | Where-Object { $_.clientId -eq "identity-hub-sp" } | Select-Object -First 1
    if ($null -eq $app) {
        $created = Invoke-JsonPost "$IdpBaseUrl/api/clients" @{
            clientName = "Identity Hub SAML"
            ssoType = "saml"
            clientId = "identity-hub-sp"
            sub = "username"
            protocolConfig = @{
                acsUrl = $AcsUrl
                nameidFormat = "urn:oasis:names:tc:SAML:1.1:nameid-format:unspecified"
                attributeMappings = @(
                    @{ samlAttr = "displayName"; userAttr = "displayName" }
                )
            }
        } $IdpSession
        return $created.data
    }
    if ($app.protocolConfig.acsUrl -ne $AcsUrl) {
        throw "kw-idp-simple application identity-hub-sp ACS is '$($app.protocolConfig.acsUrl)', expected '$AcsUrl'."
    }
    return $app
}

function Update-IdentityHubSamlInstance {
    param([string]$Certificate)
    $attributes = @{
        idpEntityId = "idp-demo3"
        idpSsoUrl = "$IdpBaseUrl/saml/sso"
        spEntityId = "identity-hub-sp"
        acsUrl = "$IdentityHubBaseUrl/api/bff/v2.0/public/authenticate/saml/callback"
        idpCertificate = $Certificate
        nameIdFormat = "urn:oasis:names:tc:SAML:1.1:nameid-format:unspecified"
        displayNameAttribute = "displayName"
    } | ConvertTo-Json -Compress
    $escaped = $attributes.Replace("'", "''")
    $sql = "UPDATE authentication_plugin_instance SET " +
        "auth_plugin_attributes = '$escaped', update_time = UNIX_TIMESTAMP() * 1000 " +
        "WHERE authentication_plugin_instance_id = 'saml';"
    # 不能把含双引号的 JSON 直接作为 mysql -e 参数：Windows 原生参数解析会吞掉引号。
    $sqlFile = [System.IO.Path]::GetTempFileName()
    try {
        [System.IO.File]::WriteAllText($sqlFile, $sql, [System.Text.UTF8Encoding]::new($false))
        $mysqlArgs = @("--default-character-set=utf8mb4", "--host=$MySqlHost", "--port=$MySqlPort", "-u$MySqlUser", $IdentityHubDatabase)
        if (-not [string]::IsNullOrEmpty($MySqlPassword)) {
            $mysqlArgs = @("--default-character-set=utf8mb4", "--host=$MySqlHost", "--port=$MySqlPort", "-u$MySqlUser", "-p$MySqlPassword", $IdentityHubDatabase)
        }
        $process = Start-Process -FilePath $MySqlExe -ArgumentList $mysqlArgs -RedirectStandardInput $sqlFile -NoNewWindow -Wait -PassThru
        if ($process.ExitCode -ne 0) {
            throw "mysql failed to update the identity-hub SAML instance."
        }
    } finally {
        Remove-Item -LiteralPath $sqlFile -ErrorAction SilentlyContinue
    }
}

function Get-MetadataCertificate {
    param([long]$ApplicationId)
    $metadata = (Invoke-WebRequest -Uri "$IdpBaseUrl/saml/metadata?id=$ApplicationId" -UseBasicParsing).Content
    $match = [regex]::Match($metadata, '<ds:X509Certificate>([^<]+)</ds:X509Certificate>')
    if (-not $match.Success) {
        throw "IdP metadata did not contain an X509 certificate."
    }
    return $match.Groups[1].Value
}

try {
    $health = Invoke-RestMethod -Uri "$IdentityHubBaseUrl/api/open/v2.0/public/portal/user/index" -WebSession (New-WebSession)
    if ($health.code -ne 200) { throw "identity-hub is not healthy." }
} catch {
    throw "identity-hub is not reachable at $IdentityHubBaseUrl. Start identity-hub-starter first. $($_.Exception.Message)"
}

$idpSession = New-WebSession
try {
    Invoke-JsonPost "$IdpBaseUrl/auth/login" @{
        username = $IdpAdminUser
        password = $IdpAdminPassword
    } $idpSession | Out-Null
} catch {
    throw "Unable to login to kw-idp-simple at $IdpBaseUrl. $($_.Exception.Message)"
}

if (-not $SkipSetup) {
    Write-Host "Preparing kw-idp-simple SAML application and identity-hub instance..."
    $app = Ensure-IdpSamlApplication $idpSession "$IdentityHubBaseUrl/api/bff/v2.0/public/authenticate/saml/callback"
    $certificate = Get-MetadataCertificate $app.id
    Update-IdentityHubSamlInstance $certificate
    Write-Host "SAML application id=$($app.id), certificate length=$($certificate.Length)."
}

$hubSession = New-WebSession
Invoke-RestMethod -Uri "$IdentityHubBaseUrl/api/open/v2.0/public/portal/user/index" -WebSession $hubSession | Out-Null
$csrf = Get-CookieValue $hubSession $IdentityHubBaseUrl "idaas_csrf_token"
if (-not $csrf) { throw "identity-hub did not issue a CSRF cookie." }

# 登录必须从应用授权进入：用 portal 应用创建登录态，再选 SAML 认证源。
$redirectUri = [uri]::EscapeDataString("/frontend/portal/#/oidc/callback")
$nonce = [guid]::NewGuid().ToString("N")
$authorizeUrl = "$IdentityHubBaseUrl/application/oidc/authorize?client_id=identity-hub-portal" +
    "&redirect_uri=$redirectUri&response_type=code&state=e2e&scope=openid&nonce=$nonce"
$authorize = Invoke-WebRequest -Uri $authorizeUrl -WebSession $hubSession -UseBasicParsing -MaximumRedirection 5
$fragment = $authorize.BaseResponse.ResponseUri.Fragment
$fragmentQuery = if ($fragment.Contains("?")) { $fragment.Substring($fragment.IndexOf("?") + 1) } else { "" }
$loginStateId = [System.Web.HttpUtility]::ParseQueryString($fragmentQuery)["loginStateId"]
if (-not $loginStateId) { throw "application authorize did not return a loginStateId." }

$listUri = "$IdentityHubBaseUrl/api/open/v2.0/public/login/list_first_authns?loginStateId=$([uri]::EscapeDataString($loginStateId))"
$list = Invoke-RestMethod -Uri $listUri -WebSession $hubSession
$saml = $list.data.items | Where-Object { $_.authenticationPluginId -eq "system_plugin_saml" } | Select-Object -First 1
if ($null -eq $saml) {
    throw "Authentication source list does not contain system_plugin_saml. Check the SAML instance row."
}

$beginUri = "$IdentityHubBaseUrl/api/open/v2.0/public/login/begin_first_auth?loginStateId=$([uri]::EscapeDataString($loginStateId))&authenticationPluginInstanceId=saml"
$begin = Invoke-RestMethod -Uri $beginUri -WebSession $hubSession
$locationUrl = $begin.data.locationURL
$traceId = $begin.data.traceId
if (-not $locationUrl -or -not $traceId) { throw "begin_first_auth did not return locationURL/traceId." }

$relayState = [System.Web.HttpUtility]::ParseQueryString(([uri]$locationUrl).Query)["RelayState"]
if (-not $relayState) { throw "begin_first_auth redirect URL did not contain RelayState." }
$hubSession.Cookies.Add((New-Object System.Net.Cookie(
    "saml_relay_state", $relayState, "/", ([uri]$IdentityHubBaseUrl).Host)))

$ssoSession = if ($FreshIdpSession) { New-WebSession } else { $idpSession }
$ssoResponse = Invoke-WebRequest -Uri $locationUrl -WebSession $ssoSession -UseBasicParsing
if ($FreshIdpSession) {
    # 首次访问时 IdP 会跳转登录页；登录后回到暂存的 SAML 请求。
    $redirectTarget = [System.Web.HttpUtility]::ParseQueryString(
        $ssoResponse.BaseResponse.ResponseUri.Query)["redirect"]
    if (-not $redirectTarget) {
        throw "Fresh IdP session did not redirect to the login page."
    }
    Invoke-JsonPost "$IdpBaseUrl/auth/login" @{
        username = $IdpAdminUser
        password = $IdpAdminPassword
    } $ssoSession | Out-Null
    $ssoResponse = Invoke-WebRequest -Uri ($IdpBaseUrl + $redirectTarget) -WebSession $ssoSession -UseBasicParsing
}
$html = $ssoResponse.Content
if ($html -notmatch 'name="SAMLResponse"') {
    throw "kw-idp-simple did not return an auto-post SAMLResponse. Confirm the IdP session is valid."
}
$acsUrl = [regex]::Match($html, '<form[^>]*action="([^"]+)"').Groups[1].Value
$samlResponse = [regex]::Match($html, 'name="SAMLResponse" value="([^"]+)"').Groups[1].Value
$relayFromIdp = [regex]::Match($html, 'name="RelayState" value="([^"]+)"').Groups[1].Value
if (-not $acsUrl -or -not $samlResponse) { throw "Unable to parse the IdP auto-post form." }

$formBody = "SAMLResponse=" + [uri]::EscapeDataString($samlResponse) +
    "&RelayState=" + [uri]::EscapeDataString($relayFromIdp)
$callbackRequest = [System.Net.HttpWebRequest]::Create($acsUrl)
$callbackRequest.Method = "POST"
$callbackRequest.ContentType = "application/x-www-form-urlencoded"
$callbackRequest.AllowAutoRedirect = $false
$callbackRequest.CookieContainer = $hubSession.Cookies
$formBytes = [System.Text.Encoding]::UTF8.GetBytes($formBody)
$callbackRequest.ContentLength = $formBytes.Length
$requestStream = $callbackRequest.GetRequestStream()
$requestStream.Write($formBytes, 0, $formBytes.Length)
$requestStream.Close()
try {
    $callbackResponse = $callbackRequest.GetResponse()
} catch [System.Net.WebException] {
    $callbackResponse = $_.Exception.Response
    if ($null -eq $callbackResponse) { throw }
}
$callbackLocation = $callbackResponse.Headers["Location"]
$callbackResponse.Close()
if (-not $callbackLocation) { throw "SAML callback did not return a redirect location." }

$callbackUri = [uri]$callbackLocation
$callbackQuery = $callbackUri.Query.TrimStart("?")
$callbackFragment = $callbackUri.Fragment
if ($callbackFragment.Contains("?")) {
    $callbackQuery = $callbackFragment.Substring($callbackFragment.IndexOf("?") + 1)
}
$callbackParams = [System.Web.HttpUtility]::ParseQueryString($callbackQuery)
$callbackError = $callbackParams["error"]
if ($callbackError) { throw "SAML callback failed: $callbackError" }
$callbackLoginStateId = $callbackParams["loginStateId"]
$callbackTraceId = $callbackParams["traceId"]
if (-not $callbackLoginStateId -or -not $callbackTraceId) {
    throw "SAML callback redirect did not contain loginStateId/traceId: $callbackLocation"
}

$csrf = Get-CookieValue $hubSession $IdentityHubBaseUrl "idaas_csrf_token"
$finish = Invoke-JsonPost "$IdentityHubBaseUrl/api/open/v2.0/public/login/finish_first_auth?__csrf_token=$([uri]::EscapeDataString($csrf))" @{
    loginStateId = $callbackLoginStateId
    traceId = $callbackTraceId
} $hubSession
$stage = $finish.data.currentSteps.stage
if ($stage -ne "LOGIN_COMPLETE") { throw "finish_first_auth returned stage '$stage', expected LOGIN_COMPLETE." }

$csrf = Get-CookieValue $hubSession $IdentityHubBaseUrl "idaas_csrf_token"
$fetch = Invoke-JsonPost "$IdentityHubBaseUrl/api/open/v2.0/public/login/fetch_result?__csrf_token=$([uri]::EscapeDataString($csrf))" @{
    loginStateId = $callbackLoginStateId
} $hubSession
if ($null -eq $fetch.data.crossSiteRedirectDirective) {
    throw "fetch_result did not return a crossSiteRedirectDirective."
}

Write-Host ""
Write-Host "SAML live e2e passed"
Write-Host "  traceId        : $($callbackTraceId)"
Write-Host "  finish_stage   : $stage"
Write-Host "  login_state    : $callbackLoginStateId"
