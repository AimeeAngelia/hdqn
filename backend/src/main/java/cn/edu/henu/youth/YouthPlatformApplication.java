package cn.edu.henu.youth;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class YouthPlatformApplication {

  public static void main(String[] args) {
    SpringApplication.run(YouthPlatformApplication.class, args);
  }
}
