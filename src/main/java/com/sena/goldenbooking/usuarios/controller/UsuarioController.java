package com.sena.goldenbooking.usuarios.controller;

import java.util.Map;

import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import com.sena.goldenbooking.auth.service.RateLimitService;
import com.sena.goldenbooking.compartido.exception.AccesoDenegadoException;
import com.sena.goldenbooking.compartido.web.Paginacion;
import com.sena.goldenbooking.security.AutenticacionUtils;
import com.sena.goldenbooking.usuarios.dto.UsuarioDto;
import com.sena.goldenbooking.usuarios.dto.UsuarioRegistroDto;
import com.sena.goldenbooking.usuarios.model.Rol;
import com.sena.goldenbooking.usuarios.service.UsuarioService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

@Tag(name = "Usuarios", description = "Registro, perfil y administración de usuarios.")
@RestController
@RequestMapping("/api/usuarios")
public class UsuarioController {

    // Registros por IP: cada uno envía un correo, y el plan gratis de Brevo tiene un
    // máximo diario. Sin límite, cualquiera podía gastarlo o llenar la base de cuentas.
    private static final int MAX_REGISTROS_IP = 10;
    private static final int VENTANA_REGISTRO_MINUTOS = 60;

    private final UsuarioService usuarioService;
    private final RateLimitService rateLimitService;

    public UsuarioController(UsuarioService usuarioService, RateLimitService rateLimitService) {
        this.usuarioService = usuarioService;
        this.rateLimitService = rateLimitService;
    }

    // POST /api/usuarios/registro
    @PostMapping("/registro")
    public ResponseEntity<UsuarioRegistroDto> registrar(@Valid @RequestBody UsuarioRegistroDto dto,
                                                        HttpServletRequest request) {
        String claveLimite = "registro:" + request.getRemoteAddr();
        rateLimitService.verificarNoBloqueado(claveLimite, MAX_REGISTROS_IP);
        rateLimitService.registrarIntento(claveLimite, VENTANA_REGISTRO_MINUTOS);
        return ResponseEntity.status(HttpStatus.CREATED).body(usuarioService.registrarUsuario(dto));
    }

    // POST /api/usuarios?rol=ROL_ADMIN — el ADMIN crea una cuenta con el rol elegido, ya verificada
    @PostMapping
    public ResponseEntity<UsuarioRegistroDto> crearPorAdmin(@Valid @RequestBody UsuarioRegistroDto dto,
                                                            @RequestParam(defaultValue = "ROL_CLIENTE") Rol rol) {
        return ResponseEntity.status(HttpStatus.CREATED).body(usuarioService.crearPorAdmin(dto, rol));
    }

    // GET /api/usuarios
    @GetMapping
    public ResponseEntity<Map<String, Object>> listar(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {

        Pageable pageable = Paginacion.de(page, size);
        var paginaUsuarios = usuarioService.listarUsuariosPaginados(pageable);

        Map<String, Object> respuesta = Map.of(
            "contenido",       paginaUsuarios.getContent(),
            "paginaActual",    paginaUsuarios.getNumber(),
            "totalPaginas",    paginaUsuarios.getTotalPages(),
            "totalElementos",  paginaUsuarios.getTotalElements()
        );
        return ResponseEntity.ok(respuesta);
    }

    // GET /api/usuarios/{id}
    @GetMapping("/{id}")
    public ResponseEntity<UsuarioDto> obtenerPorId(@PathVariable String id) {
        return ResponseEntity.ok(usuarioService.obtenerPorId(id));
    }

    // GET /api/usuarios/doc/{docNum} — recepción solo encuentra clientes, no cuentas del personal
    @GetMapping("/doc/{docNum}")
    public ResponseEntity<UsuarioDto> obtenerPorDoc(@PathVariable String docNum, Authentication authentication) {
        return ResponseEntity.ok(AutenticacionUtils.esAdmin(authentication)
                ? usuarioService.obtenerPorDocNum(docNum)
                : usuarioService.obtenerClientePorDocNum(docNum));
    }

    // PUT /api/usuarios/{id}
    @PutMapping("/{id}")
    public ResponseEntity<UsuarioDto> actualizar(@PathVariable String id, @RequestBody UsuarioDto dto,
                                                 Authentication authentication) {
        return ResponseEntity.ok(usuarioService.actualizarUsuario(id, dto, authentication.getName()));
    }

    // DELETE /api/usuarios/{id}
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable String id) {
        usuarioService.eliminarUsuario(id);
        return ResponseEntity.noContent().build();
    }

    // GET /api/usuarios/perfil/{id} — el usuario obtiene su propio perfil
    // Un ADMIN puede consultar el perfil de cualquiera; los demás solo el suyo (fix IDOR).
    @GetMapping("/perfil/{id}")
    public ResponseEntity<UsuarioDto> obtenerPerfil(@PathVariable String id, Authentication authentication) {
        validarPropioPerfil(id, authentication);
        return ResponseEntity.ok(usuarioService.obtenerPorId(id));
    }

    // PATCH /api/usuarios/perfil/{id} — el usuario actualiza su propio perfil
    // Un ADMIN puede editar el perfil de cualquiera; los demás solo el suyo (fix IDOR).
    @PatchMapping("/perfil/{id}")
    public ResponseEntity<UsuarioDto> actualizarPerfil(
            @PathVariable String id,
            @RequestBody Map<String, String> campos,
            Authentication authentication) {
        validarPropioPerfil(id, authentication);
        return ResponseEntity.ok(usuarioService.actualizarPerfil(id, campos, authentication.getName()));
    }

    // Un ADMIN puede operar sobre el perfil de cualquiera. Los demás roles solo
    // sobre el suyo: se compara el {id} de la URL contra el ID resuelto desde
    // el JWT, en vez de confiar en lo que venga en la ruta.
    private void validarPropioPerfil(String id, Authentication authentication) {
        boolean esAdmin = AutenticacionUtils.esAdmin(authentication);
        if (esAdmin) {
            return;
        }
        String propioId = usuarioService.obtenerIdPorUsername(authentication.getName());
        if (!propioId.equals(id)) {
            throw new AccesoDenegadoException("No tienes permiso para acceder a este perfil.");
        }
    }
}