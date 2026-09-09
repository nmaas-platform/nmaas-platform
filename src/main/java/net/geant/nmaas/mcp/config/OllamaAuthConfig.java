package net.geant.nmaas.mcp.config;

import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.net.http.HttpClient;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;

@Configuration

public class OllamaAuthConfig {
    
//    @Bean
//    OllamaApi ollamaApi(
//            @Value("${spring.ai.ollama.base-url}") String baseUrl,
//            @Value("${openwebui.api-key}") String apiKey) {
//
//        RestClient.Builder restClientBuilder = RestClient.builder()
//                .requestInterceptor((request, body, execution) -> {
//                    request.getHeaders().add("Authorization", "Bearer " + apiKey);
//                    return execution.execute(request, body);
//                });
//
//        return OllamaApi.builder()
//                .baseUrl(baseUrl)
//                .restClientBuilder(restClientBuilder)
//                .build();
//    }

    @Bean
    OllamaApi ollamaApi(
            @Value("${spring.ai.ollama.base-url}") String baseUrl,
            @Value("${openwebui.api-key}") String apiKey) throws Exception {

        TrustManager[] trustAllCerts = new TrustManager[] {
                new X509TrustManager() {
                    public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
                    public void checkClientTrusted(X509Certificate[] certs, String authType) {}
                    public void checkServerTrusted(X509Certificate[] certs, String authType) {}
                }
        };

        SSLContext sslContext = SSLContext.getInstance("TLS");
        sslContext.init(null, trustAllCerts, new SecureRandom());

        HttpClient jdkHttpClient = HttpClient.newBuilder()
                .sslContext(sslContext)
                .build();

        RestClient.Builder restClientBuilder = RestClient.builder()
                .requestFactory(new JdkClientHttpRequestFactory(jdkHttpClient))
                .requestInterceptor((request, body, execution) -> {
                    request.getHeaders().add("Authorization", "Bearer " + apiKey);
                    return execution.execute(request, body);
                });

        return OllamaApi.builder()
                .baseUrl(baseUrl)
                .restClientBuilder(restClientBuilder)
                .build();
    }
}

