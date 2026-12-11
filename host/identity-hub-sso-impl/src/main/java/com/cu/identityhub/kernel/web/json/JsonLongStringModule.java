package com.cu.identityhub.kernel.web.json;

import com.cu.identityhub.core.json.JsonLongString;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.BeanDescription;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.SerializationConfig;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.ser.BeanPropertyWriter;
import tools.jackson.databind.ser.ValueSerializerModifier;

import java.lang.reflect.Array;
import java.util.List;

/**
 * 只对标注 {@link JsonLongString} 的字段把 long/Long 序列化为字符串，
 * 并允许这些字段从字符串或数字反序列化。未标注字段保持原有 JSON 类型。
 *
 * @author kewen
 * @since 2026-12-09
 */
@Component
public class JsonLongStringModule extends SimpleModule {

    public JsonLongStringModule() {
        super("JsonLongStringModule");
        setSerializerModifier(new LongStringSerializerModifier());
        addDeserializer(Long.class, new StringOrNumberLongDeserializer());
        addDeserializer(Long.TYPE, new StringOrNumberLongDeserializer());
    }

    /**
     * 只改写带注解的 Bean 属性序列化器。
     *
     * @author kewen
     * @since 2026-12-09
     */
    private static final class LongStringSerializerModifier extends ValueSerializerModifier {

        @Override
        public List<BeanPropertyWriter> changeProperties(SerializationConfig config,
                                                          BeanDescription.Supplier beanDescription,
                                                          List<BeanPropertyWriter> beanProperties) {
            for (BeanPropertyWriter property : beanProperties) {
                if (property.getAnnotation(JsonLongString.class) != null) {
                    property.assignSerializer(new LongStringSerializer());
                }
            }
            return beanProperties;
        }
    }

    /**
     * 标量和集合都按字符串输出。
     *
     * @author kewen
     * @since 2026-12-09
     */
    private static final class LongStringSerializer extends ValueSerializer<Object> {

        @Override
        public void serialize(Object value, JsonGenerator generator, SerializationContext context)
                throws JacksonException {
            if (value == null) {
                generator.writeNull();
                return;
            }
            if (value instanceof Iterable<?> iterable) {
                generator.writeStartArray();
                for (Object item : iterable) {
                    writeElement(item, generator);
                }
                generator.writeEndArray();
                return;
            }
            if (value.getClass().isArray()) {
                generator.writeStartArray();
                int length = Array.getLength(value);
                for (int index = 0; index < length; index++) {
                    writeElement(Array.get(value, index), generator);
                }
                generator.writeEndArray();
                return;
            }
            writeElement(value, generator);
        }

        private void writeElement(Object value, JsonGenerator generator) throws JacksonException {
            if (value == null) {
                generator.writeNull();
            } else {
                generator.writeString(String.valueOf(value));
            }
        }
    }

    /**
     * 同时接受字符串和数字的 Long 反序列化器。
     *
     * @author kewen
     * @since 2026-12-09
     */
    private static final class StringOrNumberLongDeserializer extends ValueDeserializer<Long> {

        @Override
        public Long deserialize(JsonParser parser, DeserializationContext context) throws JacksonException {
            JsonToken token = parser.currentToken();
            if (token == JsonToken.VALUE_NULL) {
                return null;
            }
            if (token == JsonToken.VALUE_STRING) {
                String text = parser.getString().trim();
                if (text.isEmpty()) {
                    return null;
                }
                try {
                    return Long.valueOf(text);
                } catch (NumberFormatException e) {
                    return context.reportInputMismatch(Long.class, "Invalid long value: %s", text);
                }
            }
            if (token == JsonToken.VALUE_NUMBER_INT) {
                return parser.getLongValue();
            }
            return context.reportInputMismatch(Long.class, "Expected long or numeric string but got %s", token);
        }
    }
}
