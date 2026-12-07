package com.woorizip.common.openapi;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.woorizip.common.error.ErrorCode;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI 명세의 공통 정보 (ADR 0006).
 *
 * <p>모든 API는 기본으로 access token(Bearer)을 요구한다고 적는다. 로그인 없이 쓰는 API는
 * 컨트롤러에서 이 요구를 빼도록 표시한다.
 *
 * <p>모든 API의 오류 응답은 {@code ApiProblem} 형식이라고 적는다. 앱용 클라이언트가 오류 코드({@code code})를
 * 타입으로 알 수 있게 하려는 것이다.
 *
 * <p>응답에만 쓰이는 스키마는 속성을 모두 필수로 적는다. 앱용 클라이언트의 응답 타입이 선택 필드({@code ?})투성이가
 * 되지 않게 하려는 것이다(docs/plans/app.md PR 1-2).
 */
@Configuration(proxyBeanMethods = false)
class OpenApiConfig {

	static final String BEARER = "bearer";

	@Bean
	OpenAPI openApi() {
		return new OpenAPI().info(new Info().title("우리.zip API").version("v0"))
			.components(new Components().addSecuritySchemes(BEARER,
					new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
			.addSecurityItem(new SecurityRequirement().addList(BEARER));
	}

	/** 모든 API에 오류 응답(default)을 붙인다. 형식은 common.error.ApiProblem과 같다. */
	@Bean
	OpenApiCustomizer errorResponses() {
		return openApi -> {
			Schema<?> fieldError = new ObjectSchema().addProperty("field", new StringSchema())
				.addProperty("message", new StringSchema())
				.required(List.of("field", "message"));
			Schema<?> problem = new ObjectSchema().addProperty("type", new StringSchema())
				.addProperty("title", new StringSchema())
				.addProperty("status", new IntegerSchema())
				.addProperty("detail", new StringSchema())
				.addProperty("instance", new StringSchema())
				.addProperty("code",
						new StringSchema()._enum(Arrays.stream(ErrorCode.values()).map(Enum::name).toList()))
				.addProperty("errors", new ArraySchema().items(new Schema<>().$ref("#/components/schemas/ApiFieldError")))
				.required(List.of("status", "code"));
			openApi.getComponents().addSchemas("ApiProblem", problem).addSchemas("ApiFieldError", fieldError);
			ApiResponse error = new ApiResponse().description("오류. 앱은 code로 처리 방식을 정한다")
				.content(new Content().addMediaType("application/problem+json",
						new MediaType().schema(new Schema<>().$ref("#/components/schemas/ApiProblem"))));
			openApi.getPaths()
				.values()
				.forEach(path -> path.readOperations()
					.forEach(operation -> operation.getResponses().addApiResponse("default", error)));
		};
	}

	/**
	 * 응답에만 쓰이는 스키마의 속성을 모두 필수로 표시한다. 서버는 null인 필드도 키를 빼지 않고 null로 보내므로(Jackson
	 * 기본값) 응답 필드는 늘 있다. 비어 있을 수 있는 필드는 응답 레코드에 {@code @Nullable}을 달아 명세 타입에 null을 더한다
	 * ({@code springdoc.model-converters.java-nullable-property-customizer.enabled}).
	 *
	 * <p>요청 스키마는 검증 주석({@code @NotBlank} 등)으로 필수를 정하므로 바꾸지 않는다. 이미 필수 목록이 있는 스키마도
	 * 그대로 둔다. {@code ApiProblem}은 null인 필드를 빼고 보내므로 {@code status}와 {@code code}만 필수다.
	 */
	@Bean
	OpenApiCustomizer responseFieldsRequired() {
		return openApi -> {
			@SuppressWarnings("rawtypes")
			Map<String, Schema> schemas = openApi.getComponents().getSchemas();
			Set<String> requestSchemas = new HashSet<>();
			Set<String> responseSchemas = new HashSet<>();
			openApi.getPaths().values().forEach(path -> path.readOperations().forEach(operation -> {
				if (operation.getParameters() != null) {
					operation.getParameters().forEach(parameter -> collect(parameter.getSchema(), schemas, requestSchemas));
				}
				if (operation.getRequestBody() != null && operation.getRequestBody().getContent() != null) {
					operation.getRequestBody()
						.getContent()
						.values()
						.forEach(media -> collect(media.getSchema(), schemas, requestSchemas));
				}
				if (operation.getResponses() != null) {
					operation.getResponses()
						.values()
						.stream()
						.filter(response -> response.getContent() != null)
						.forEach(response -> response.getContent()
							.values()
							.forEach(media -> collect(media.getSchema(), schemas, responseSchemas)));
				}
			}));
			responseSchemas.removeAll(requestSchemas);
			for (String name : responseSchemas) {
				Schema<?> schema = schemas.get(name);
				boolean hasRequired = schema != null && schema.getRequired() != null && !schema.getRequired().isEmpty();
				if (schema != null && schema.getProperties() != null && !hasRequired) {
					schema.setRequired(new ArrayList<>(schema.getProperties().keySet()));
				}
			}
		};
	}

	/** {@code schema}에서 이어지는 컴포넌트 스키마 이름을 모두 모은다. */
	@SuppressWarnings("rawtypes")
	private static void collect(Schema<?> schema, Map<String, Schema> schemas, Set<String> names) {
		if (schema == null) {
			return;
		}
		if (schema.get$ref() != null) {
			String name = schema.get$ref().substring(schema.get$ref().lastIndexOf('/') + 1);
			if (names.add(name)) {
				collect(schemas.get(name), schemas, names);
			}
			return;
		}
		if (schema.getProperties() != null) {
			schema.getProperties().values().forEach(property -> collect(property, schemas, names));
		}
		collect(schema.getItems(), schemas, names);
		collectAll(schema.getAllOf(), schemas, names);
		collectAll(schema.getAnyOf(), schemas, names);
		collectAll(schema.getOneOf(), schemas, names);
		if (schema.getAdditionalProperties() instanceof Schema<?> additional) {
			collect(additional, schemas, names);
		}
	}

	@SuppressWarnings("rawtypes")
	private static void collectAll(List<Schema> parts, Map<String, Schema> schemas, Set<String> names) {
		if (parts != null) {
			parts.forEach(part -> collect(part, schemas, names));
		}
	}

}
