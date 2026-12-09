package com.pandora.borrowing;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

@SpringBootApplication
@EnableFeignClients
public class BorrowingReservationServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(BorrowingReservationServiceApplication.class, args);
    }
}
