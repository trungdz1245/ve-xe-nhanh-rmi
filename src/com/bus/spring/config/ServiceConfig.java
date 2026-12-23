package com.bus.spring.config;

import com.bus.server.repository.UserRepository;
import com.bus.server.service.*;
import com.bus.spring.email.EmailService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ServiceConfig {

    @Value("${app.password-reset.token-expiry-minutes:30}")
    private int tokenExpiryMinutes;

    @Value("${app.password-reset.max-requests-per-hour:3}")
    private int maxRequestsPerHour;

    @Bean
    public AuthService authService() {
        return new AuthService();
    }

    @Bean
    public CustomerService customerService(EmailService emailService) {
        CustomerService svc = new CustomerService();
        svc.setEmailService(emailService);
        com.bus.server.rmi.BusBookingRmiServiceImpl.setSharedEmailService(emailService);
        return svc;
    }

    @Bean
    public BookingExchangeService bookingExchangeService(EmailService emailService) {
        BookingExchangeService svc = new BookingExchangeService();
        svc.setEmailService(emailService);
        return svc;
    }

    @Bean
    public PasswordResetService passwordResetService(EmailService emailService) {
        PasswordResetService svc = new PasswordResetService();
        svc.setEmailService(emailService);
        svc.setTokenExpiryMinutes(tokenExpiryMinutes);
        svc.setMaxRequestsPerHour(maxRequestsPerHour);
        return svc;
    }

    @Bean
    public DriverService driverService() {
        return new DriverService();
    }

    @Bean
    public AdminService adminService() {
        return new AdminService();
    }

    @Bean
    public ChatService chatService() {
        return new ChatService();
    }

    @Bean
    public UserRepository userRepository() {
        return new UserRepository();
    }

    @Bean
    public GoogleMapsService googleMapsService() {
        return new GoogleMapsService();
    }

    @Bean
    public AiEngineClientService aiEngineClientService() {
        return new AiEngineClientService();
    }
}
