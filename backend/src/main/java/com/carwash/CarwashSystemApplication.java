package com.carwash;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.util.TimeZone;

@SpringBootApplication
public class CarwashSystemApplication {

	/** 店家所在時區；所有 LocalDate.now() / LocalDateTime.now() 都以此為準 */
	public static final String ZONE = "Asia/Taipei";

	public static void main(String[] args) {
		// 正式機（EC2）直接用 java -jar 啟動、主機時區是 UTC，不設定的話訂單時間會慢 8 小時、
		// 「今天」的訂單也會在台灣早上 8 點才換日。在程式裡設定，不依賴啟動參數或主機設定。
		TimeZone.setDefault(TimeZone.getTimeZone(ZONE));
		SpringApplication.run(CarwashSystemApplication.class, args);
	}

}
