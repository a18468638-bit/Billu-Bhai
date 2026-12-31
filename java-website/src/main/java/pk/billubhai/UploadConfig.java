package pk.billubhai;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Paths;

/** Serves uploaded product photos from ./uploads at /uploads/**. */
@Configuration
public class UploadConfig implements WebMvcConfigurer {
 @Override
 public void addResourceHandlers(ResourceHandlerRegistry registry) {
  String location = Paths.get("uploads").toAbsolutePath().toUri().toString();
  registry.addResourceHandler("/uploads/**").addResourceLocations(location);
 }
}
