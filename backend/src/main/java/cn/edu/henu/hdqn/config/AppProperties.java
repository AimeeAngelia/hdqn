package cn.edu.henu.hdqn.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public class AppProperties {

  private String password = "HdqnAdmin2026";
  private String secret = "change-me-in-production-hdqn-2026";
  private String timezone = "Asia/Shanghai";
  private String cookieSecure = "auto";
  private int sessionDays = 7;
  private int loginWindowMinutes = 10;
  private int loginMaxFailures = 10;
  private String corsAllowOrigin = "";
  private boolean seedDefaultDicts = true;
  private String uploadDir = "./uploads";
  private String dataDir = "./data";
  private boolean autoCreateAdmin = true;

  public String getPassword() {
    return password;
  }

  public void setPassword(String password) {
    this.password = password;
  }

  public String getSecret() {
    return secret;
  }

  public void setSecret(String secret) {
    this.secret = secret;
  }

  public String getTimezone() {
    return timezone;
  }

  public void setTimezone(String timezone) {
    this.timezone = timezone;
  }

  public String getCookieSecure() {
    return cookieSecure;
  }

  public void setCookieSecure(String cookieSecure) {
    this.cookieSecure = cookieSecure;
  }

  public int getSessionDays() {
    return sessionDays;
  }

  public void setSessionDays(int sessionDays) {
    this.sessionDays = sessionDays;
  }

  public int getLoginWindowMinutes() {
    return loginWindowMinutes;
  }

  public void setLoginWindowMinutes(int loginWindowMinutes) {
    this.loginWindowMinutes = loginWindowMinutes;
  }

  public int getLoginMaxFailures() {
    return loginMaxFailures;
  }

  public void setLoginMaxFailures(int loginMaxFailures) {
    this.loginMaxFailures = loginMaxFailures;
  }

  public String getCorsAllowOrigin() {
    return corsAllowOrigin;
  }

  public void setCorsAllowOrigin(String corsAllowOrigin) {
    this.corsAllowOrigin = corsAllowOrigin;
  }

  public boolean isSeedDefaultDicts() {
    return seedDefaultDicts;
  }

  public void setSeedDefaultDicts(boolean seedDefaultDicts) {
    this.seedDefaultDicts = seedDefaultDicts;
  }

  public String getUploadDir() {
    return uploadDir;
  }

  public void setUploadDir(String uploadDir) {
    this.uploadDir = uploadDir;
  }

  public String getDataDir() {
    return dataDir;
  }

  public void setDataDir(String dataDir) {
    this.dataDir = dataDir;
  }

  public boolean isAutoCreateAdmin() {
    return autoCreateAdmin;
  }

  public void setAutoCreateAdmin(boolean autoCreateAdmin) {
    this.autoCreateAdmin = autoCreateAdmin;
  }
}
