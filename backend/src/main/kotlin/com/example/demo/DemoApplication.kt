package com.example.demo

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication

// 启动类注解：标记这是 Spring Boot 项目的入口
@SpringBootApplication
class DemoApplication

// main 方法：项目启动入口
fun main(args: Array<String>) {
	runApplication<DemoApplication>(*args)
}