package cl.duoc.pedidos360.ms_analytics_recommendations.config;

import cl.duoc.pedidos360.ms_analytics_recommendations.security.TokenRequiredInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Exige token legible en todas las rutas /analytics/** */
@Configuration
@RequiredArgsConstructor
public class WebConfig implements WebMvcConfigurer {

    private final TokenRequiredInterceptor tokenRequiredInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(tokenRequiredInterceptor).addPathPatterns("/analytics/**");
    }
}
