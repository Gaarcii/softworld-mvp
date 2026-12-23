package com.softworld.backend.compartido;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Hora del sistema. Las clases que dependen del tiempo reciben el {@link Clock}, y los tests pueden usar otro. */
@Configuration(proxyBeanMethods = false)
public class ConfiguracionReloj {

	@Bean
	Clock reloj() {
		return Clock.systemUTC();
	}

}
