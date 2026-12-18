package co.com.bancolombia.api;

import org.springdoc.core.annotations.RouterOperation;
import org.springdoc.core.annotations.RouterOperations;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.ServerResponse;

import static org.springframework.web.reactive.function.server.RequestPredicates.*;
import static org.springframework.web.reactive.function.server.RouterFunctions.route;

@Configuration
public class RouterRest {

    private static final String BASE_PATH = "/api/v1/clientes";

    @Bean
    @RouterOperations({

            @RouterOperation(
                    path = "/api/v1/clientes",
                    method = RequestMethod.POST,
                    beanClass = Handler.class,
                    beanMethod = "crearCliente"
            ),

            @RouterOperation(
                    path = "/api/v1/clientes",
                    method = RequestMethod.GET,
                    beanClass = Handler.class,
                    beanMethod = "listarClientes"
            ),

            @RouterOperation(
                    path = "/api/v1/clientes/{id}",
                    method = RequestMethod.GET,
                    beanClass = Handler.class,
                    beanMethod = "buscarCliente"
            ),

            @RouterOperation(
                    path = "/api/v1/clientes/{id}",
                    method = RequestMethod.DELETE,
                    beanClass = Handler.class,
                    beanMethod = "eliminarCliente"
            )
    })
    public RouterFunction<ServerResponse> routerFunction(Handler handler) {

        return route(POST(BASE_PATH), handler::crearCliente)
                .andRoute(GET(BASE_PATH), handler::listarClientes)
                .andRoute(GET(BASE_PATH + "/{id}"), handler::buscarCliente)
                .andRoute(DELETE(BASE_PATH + "/{id}"), handler::eliminarCliente);
    }
}