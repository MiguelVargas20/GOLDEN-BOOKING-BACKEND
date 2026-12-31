package com.sena.goldenbooking;

import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.beans.factory.annotation.AnnotatedBeanDefinition;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.beans.factory.support.BeanDefinitionRegistryPostProcessor;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.context.annotation.Import;
import org.springframework.core.type.filter.AssignableTypeFilter;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.gridfs.GridFsTemplate;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.mongodb.client.MongoClient;
import com.sena.goldenbooking.compartido.config.MongoValidatorConfig;
import com.sena.goldenbooking.compartido.email.EmailService;
import com.sena.goldenbooking.reservasdeportivas.config.EspaciosDeportivosSeeder;

/**
 * Arranca la aplicación completa sin MongoDB: cada repositorio se reemplaza por uno
 * simulado. Así la prueba nunca toca una base real, aunque el .env apunte a Atlas.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(properties = {
        "spring.autoconfigure.exclude="
                + "org.springframework.boot.mongodb.autoconfigure.MongoAutoConfiguration,"
                + "org.springframework.boot.data.mongodb.autoconfigure.DataMongoAutoConfiguration,"
                + "org.springframework.boot.data.mongodb.autoconfigure.DataMongoRepositoriesAutoConfiguration",
        "JWT_SECRET=clave-de-pruebas-de-al-menos-32-caracteres!!"
})
@Import(AplicacionSinBase.Simulados.class)
// Las tareas de arranque que preparan la base (aquí no hay) y los correos (que no salga ninguno)
@MockitoBean(types = {MongoValidatorConfig.class, EspaciosDeportivosSeeder.class, EmailService.class})
public @interface AplicacionSinBase {

    @TestConfiguration
    class Simulados {
        @Bean
        MongoClient mongoClient() {
            return mock(MongoClient.class, RETURNS_DEEP_STUBS);
        }

        @Bean
        MongoTemplate mongoTemplate() {
            return mock(MongoTemplate.class, RETURNS_DEEP_STUBS);
        }

        @Bean
        GridFsTemplate gridFsTemplate() {
            return mock(GridFsTemplate.class);
        }

        @Bean
        static BeanDefinitionRegistryPostProcessor repositoriosSimulados() {
            var buscador = new ClassPathScanningCandidateComponentProvider(false) {
                @Override
                protected boolean isCandidateComponent(AnnotatedBeanDefinition definicion) {
                    return definicion.getMetadata().isInterface();
                }
            };
            buscador.addIncludeFilter(new AssignableTypeFilter(MongoRepository.class));
            return registro -> buscador.findCandidateComponents("com.sena.goldenbooking")
                    .forEach(repo -> simular(registro, repo.getBeanClassName()));
        }

        @SuppressWarnings("unchecked")
        private static void simular(BeanDefinitionRegistry registro, String clase) {
            try {
                Class<Object> tipo = (Class<Object>) Class.forName(clase);
                registro.registerBeanDefinition(clase,
                        BeanDefinitionBuilder.genericBeanDefinition(tipo, () -> mock(tipo)).getBeanDefinition());
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
