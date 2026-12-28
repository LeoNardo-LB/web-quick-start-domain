package ${package};

import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;

/** Minimal Spring Boot configuration for @MybatisTest inside the infrastructure module. */
@SpringBootConfiguration
@EnableAutoConfiguration
@MapperScan(basePackages = "${package}.infrastructure", annotationClass = Mapper.class)
public class MyBatisTestApplication {
}
