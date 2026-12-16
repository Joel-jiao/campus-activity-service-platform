package com.yupi.springbootinit.config;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import org.apache.commons.lang3.StringUtils;
import org.springframework.boot.jackson.JsonComponent;
import org.springframework.context.annotation.Bean;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;

import java.io.IOException;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.TimeZone;

/**
 * Spring MVC Json 配置
 * <p>
 * 统一约定：Long/long → 字符串（防前端精度丢失）；Date → yyyy-MM-dd HH:mm:ss（GMT+8，与库 TIME_ZONE 对齐）。
 * 日期格式只在此处配置，禁止同时在 application.yml 中配置 spring.jackson.date-format。
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * @from <a href="https://yupi.icu">编程导航知识星球</a>
 */
@JsonComponent
public class JsonConfig {

    /**
     * 日期时间格式
     */
    private static final String DATE_PATTERN = "yyyy-MM-dd HH:mm:ss";

    /**
     * 时区，与数据库 TIME_ZONE=+08:00 保持一致
     */
    private static final String DATE_TIME_ZONE = "GMT+8";

    /**
     * 添加 Long 转 json 精度丢失的配置、Date 序列化与反序列化配置
     */
    @Bean
    public ObjectMapper jacksonObjectMapper(Jackson2ObjectMapperBuilder builder) {
        ObjectMapper objectMapper = builder.createXmlMapper(false).build();
        SimpleModule module = new SimpleModule();
        module.addSerializer(Long.class, ToStringSerializer.instance);
        module.addSerializer(Long.TYPE, ToStringSerializer.instance);
        // Date 输出 yyyy-MM-dd HH:mm:ss
        module.addSerializer(Date.class, new JsonSerializer<Date>() {
            @Override
            public void serialize(Date value, JsonGenerator gen, SerializerProvider serializers) throws IOException {
                gen.writeString(newDateFormat().format(value));
            }
        });
        // Date 输入仅接受 yyyy-MM-dd HH:mm:ss
        module.addDeserializer(Date.class, new JsonDeserializer<Date>() {
            @Override
            public Date deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
                String text = p.getText();
                if (StringUtils.isBlank(text)) {
                    return null;
                }
                try {
                    return newDateFormat().parse(text);
                } catch (ParseException e) {
                    return (Date) ctxt.handleWeirdStringValue(Date.class, text, "日期格式应为 " + DATE_PATTERN);
                }
            }
        });
        objectMapper.registerModule(module);
        return objectMapper;
    }

    /**
     * 每次创建新的格式化器，避免 SimpleDateFormat 非线程安全导致并发解析错乱
     *
     * @return 日期格式化器
     */
    private SimpleDateFormat newDateFormat() {
        SimpleDateFormat dateFormat = new SimpleDateFormat(DATE_PATTERN);
        dateFormat.setTimeZone(TimeZone.getTimeZone(DATE_TIME_ZONE));
        return dateFormat;
    }
}
