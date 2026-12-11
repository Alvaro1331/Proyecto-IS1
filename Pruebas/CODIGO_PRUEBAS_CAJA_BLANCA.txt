package com.taller;

import com.taller.models.*;
import com.taller.repositories.*;
import com.taller.security.AuthSecurityInterceptor;
import com.taller.security.RequiereRol;
import com.taller.security.TokenSessionService;
import com.taller.services.*;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.method.HandlerMethod;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.MonthDay;
import java.time.temporal.TemporalAdjusters;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * ============================================================================
 * PRUEBAS ESTRUCTURALES DE CAJA BLANCA DEL SISTEMA MOTORFLOW
 * ============================================================================
 * Suite diseñada inspeccionando el código fuente para cubrir explícitamente:
 * - Cobertura de Sentencias y Ramas (if / else / switch) [CB-01 a CB-08]
 * - Cobertura de Condiciones / MC/DC [CB-09 a CB-14]
 * - Cobertura de Caminos Independientes (Complejidad Ciclomática) [CB-15 a CB-20]
 * - Cobertura de Bucles (0, 1 y N iteraciones) [CB-21 a CB-24]
 */
public class PruebasCajaBlancaTest {

    private static final Set<MonthDay> FESTIVOS_NACIONALES = Set.of(
            MonthDay.of(1, 1),
            MonthDay.of(1, 6),
            MonthDay.of(5, 1),
            MonthDay.of(8, 15),
            MonthDay.of(10, 12),
            MonthDay.of(11, 1),
            MonthDay.of(12, 6),
            MonthDay.of(12, 8),
            MonthDay.of(12, 25)
    );

    private static LocalDate proximoLunesLaborable() {
        LocalDate candidato = LocalDate.now().plusDays(1).with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
        while (FESTIVOS_NACIONALES.contains(MonthDay.from(candidato))) {
            candidato = candidato.plusWeeks(1);
        }
        return candidato;
    }

    private static LocalDate proximoFestivoEntreSemana() {
        int anio = LocalDate.now().getYear();
        while (true) {
            for (MonthDay md : FESTIVOS_NACIONALES) {
                LocalDate fecha = md.atYear(anio);
                if (fecha.isAfter(LocalDate.now())
                        && fecha.getDayOfWeek() != DayOfWeek.SATURDAY
                        && fecha.getDayOfWeek() != DayOfWeek.SUNDAY) {
                    return fecha;
                }
            }
            anio++;
        }
    }

    private static Vehiculo crearVehiculo(Long id, String matricula) {
        Cliente cliente = new Cliente("Cliente " + id, "60000000" + id);
        cliente.setId(id);
        Vehiculo v = new Vehiculo(matricula, "Ford", "Fiesta", 2020, cliente);
        v.setId(id);
        return v;
    }

    private static CitaPrevia crearCita(Long id, LocalDate fecha, String franja, String estado, Long vehiculoId) {
        Vehiculo v = crearVehiculo(vehiculoId, "100" + vehiculoId + "AAA");
        CitaPrevia cita = new CitaPrevia(v.getCliente(), v, fecha, franja, "Revisión", "", estado);
        cita.setId(id);
        return cita;
    }

    private static Reparacion crearReparacionConMecanico(Long id, EstadoReparacion estado) {
        Vehiculo v = crearVehiculo(1L, "9999ZZZ");
        Usuario recep = new Usuario("Laura", "laura@taller.com", "hash", "600111222", Rol.RECEPCIONISTA);
        recep.setId(2L);
        Usuario mec = new Usuario("Pedro", "pedro@taller.com", "hash", "600333444", Rol.MECANICO);
        mec.setId(3L);

        Reparacion rep = new Reparacion(v, recep, "Avería caja de cambios", 350.0, 2);
        rep.setId(id);
        rep.setMecanico(mec);
        rep.setEstado(estado);
        return rep;
    }

    private static ReparacionService crearReparacionServiceBasico(Reparacion rep, boolean conPresupuestoAceptado) {
        ReparacionRepository repRepo = mock(ReparacionRepository.class);
        PresupuestoReparacionRepository presRepo = mock(PresupuestoReparacionRepository.class);
        FacturaRepository facRepo = mock(FacturaRepository.class);
        ReparacionMaterialRepository repMatRepo = mock(ReparacionMaterialRepository.class);
        IncidenciaReparacionRepository incRepo = mock(IncidenciaReparacionRepository.class);
        ConfiguracionTallerService cfgService = mock(ConfiguracionTallerService.class);

        when(repRepo.findById(rep.getId())).thenReturn(Optional.of(rep));
        when(repRepo.save(any(Reparacion.class))).thenAnswer(inv -> inv.getArgument(0));
        when(repMatRepo.findByReparacionId(rep.getId())).thenReturn(List.of());
        when(incRepo.findByReparacionIdOrderByFechaAsc(rep.getId())).thenReturn(List.of());
        when(facRepo.findByReparacionId(rep.getId())).thenReturn(Optional.empty());
        when(cfgService.obtenerConfiguracion()).thenReturn(new ConfiguracionTaller(15.0, 35.0, 2000.0));

        if (conPresupuestoAceptado) {
            PresupuestoReparacion pres = new PresupuestoReparacion(
                    "PRES-100", rep, "Diagnóstico OK", LocalDate.now().plusDays(15), 15.0, 21.0);
            pres.setId(1L);
            pres.setEstado("ACEPTADO");
            when(presRepo.findByReparacionId(rep.getId())).thenReturn(Optional.of(pres));
        } else {
            when(presRepo.findByReparacionId(rep.getId())).thenReturn(Optional.empty());
        }

        ReparacionService service = new ReparacionService();
        ReflectionTestUtils.setField(service, "reparacionRepository", repRepo);
        ReflectionTestUtils.setField(service, "presupuestoRepository", presRepo);
        ReflectionTestUtils.setField(service, "facturaRepository", facRepo);
        ReflectionTestUtils.setField(service, "reparacionMaterialRepository", repMatRepo);
        ReflectionTestUtils.setField(service, "incidenciaRepository", incRepo);
        ReflectionTestUtils.setField(service, "configuracionService", cfgService);
        return service;
    }

    // =========================================================================
    // 1. COBERTURA DE SENTENCIAS Y RAMAS — CB-01 a CB-08
    // =========================================================================
    @Nested
    @DisplayName("1. Cobertura de Sentencias y Ramas (if/else/switch)")
    class CoberturaSentenciasYRamas {

        @Test
        @DisplayName("CB-01 [Ramas]: PasswordSecurityService hashear() y coincide() en todas sus bifurcaciones")
        void cb01_PasswordSecurityTodasRamasHashearYCoincide() {
            PasswordSecurityService service = new PasswordSecurityService();

            // hashear: null y cadena vacía
            assertThrows(IllegalArgumentException.class, () -> service.hashear(null));
            assertThrows(IllegalArgumentException.class, () -> service.hashear(""));

            // hashear: texto plano vs valor ya hasheado (evita doble hash)
            String hash = service.hashear("ClaveSegura2026");
            assertTrue(service.estaHasheada(hash));
            assertEquals(hash, service.hashear(hash));
            assertFalse(service.estaHasheada(null));

            // coincide: entradas nulas/vacías, hash BCrypt y texto plano heredado
            assertFalse(service.coincide(null, hash));
            assertFalse(service.coincide("ClaveSegura2026", null));
            assertFalse(service.coincide("ClaveSegura2026", ""));
            assertTrue(service.coincide("ClaveSegura2026", hash));
            assertFalse(service.coincide("OtraClave2026", hash));
            assertTrue(service.coincide("legacy123", "legacy123"));
            assertFalse(service.coincide("otra", "legacy123"));
        }

        @Test
        @DisplayName("CB-02 [Ramas]: TokenSessionService crearSesion (rol null), obtenerSesion (expirada/vacía) y cerrarSesion")
        @SuppressWarnings("unchecked")
        void cb02_TokenSessionServiceTodasLasRamas() {
            TokenSessionService service = new TokenSessionService();

            // Rol null en crearSesion se normaliza a ""
            String tokenRolNull = service.crearSesion(1L, "user@taller.com", null);
            assertEquals("", service.obtenerSesion(tokenRolNull).rol());

            // Entradas inválidas en obtenerSesion
            assertNull(service.obtenerSesion(null));
            assertNull(service.obtenerSesion("   "));
            assertNull(service.obtenerSesion("token-que-no-existe"));

            // Rama de sesión expirada -> elimina automáticamente el token del mapa
            Map<String, TokenSessionService.SessionInfo> sesiones =
                    (Map<String, TokenSessionService.SessionInfo>) ReflectionTestUtils.getField(service, "sesiones");
            assertNotNull(sesiones);
            sesiones.put("token-caducado", new TokenSessionService.SessionInfo(
                    9L, "old@taller.com", "ADMIN", Instant.now().minusSeconds(60)));

            assertNull(service.obtenerSesion("token-caducado"));
            assertFalse(sesiones.containsKey("token-caducado"));

            // cerrarSesion con null no falla y con token válido revoca
            assertDoesNotThrow(() -> service.cerrarSesion(null));
            service.cerrarSesion(tokenRolNull);
            assertNull(service.obtenerSesion(tokenRolNull));
        }

        @Test
        @DisplayName("CB-03 [Ramas]: AuthSecurityInterceptor preHandle cubre handler no-HandlerMethod, @RequiereRol en clase y header sin Bearer")
        void cb03_AuthSecurityInterceptorTodasRamas() throws Exception {
            TokenSessionService tokenService = new TokenSessionService();
            AuthSecurityInterceptor interceptor = new AuthSecurityInterceptor();
            ReflectionTestUtils.setField(interceptor, "tokenSessionService", tokenService);

            // 1) Handler que no es HandlerMethod (ej. recurso estático) -> permite paso
            assertTrue(interceptor.preHandle(
                    new MockHttpServletRequest("GET", "/index.html"),
                    new MockHttpServletResponse(),
                    new Object()));

            // 2) Anotación @RequiereRol declarada a nivel de clase (beanType)
            @RequiereRol({"ADMIN"})
            class ClaseProtegidaController {
                public void accion() {}
            }
            HandlerMethod hmClase = new HandlerMethod(
                    new ClaseProtegidaController(),
                    ClaseProtegidaController.class.getMethod("accion"));

            // Cabecera Authorization sin prefijo "Bearer " -> 401
            MockHttpServletRequest reqBasic = new MockHttpServletRequest("GET", "/api/protegido");
            reqBasic.addHeader("Authorization", "Basic dXNlcjpwYXNz");
            MockHttpServletResponse respBasic = new MockHttpServletResponse();
            assertFalse(interceptor.preHandle(reqBasic, respBasic, hmClase));
            assertEquals(401, respBasic.getStatus());

            // Token válido de rol no permitido -> 403
            String tokenMec = tokenService.crearSesion(5L, "mec@taller.com", "MECANICO");
            MockHttpServletRequest reqMec = new MockHttpServletRequest("GET", "/api/protegido");
            reqMec.addHeader("Authorization", "Bearer " + tokenMec);
            MockHttpServletResponse respMec = new MockHttpServletResponse();
            assertFalse(interceptor.preHandle(reqMec, respMec, hmClase));
            assertEquals(403, respMec.getStatus());

            // Token ADMIN válido -> true
            String tokenAdmin = tokenService.crearSesion(1L, "admin@taller.com", "ADMIN");
            MockHttpServletRequest reqAdmin = new MockHttpServletRequest("GET", "/api/protegido");
            reqAdmin.addHeader("Authorization", "Bearer " + tokenAdmin);
            assertTrue(interceptor.preHandle(reqAdmin, new MockHttpServletResponse(), hmClase));
        }

        @Test
        @DisplayName("CB-04 [Ramas]: ConfiguracionTallerService inicialización por defecto, fallback de días y fechas corruptas")
        void cb04_ConfiguracionTallerServiceRamasInternas() {
            ConfiguracionTallerRepository repo = mock(ConfiguracionTallerRepository.class);
            ConfiguracionTallerService service = new ConfiguracionTallerService();
            ReflectionTestUtils.setField(service, "configuracionRepository", repo);

            // 1) findAll() vacío -> crea y persiste configuración por defecto
            when(repo.findAll()).thenReturn(List.of());
            when(repo.save(any(ConfiguracionTaller.class))).thenAnswer(inv -> inv.getArgument(0));

            ConfiguracionTaller porDefecto = service.obtenerConfiguracion();
            assertEquals(15.0, porDefecto.getMargenBeneficioPorcentaje());
            assertEquals(35.0, porDefecto.getPrecioHoraManoObra());
            assertEquals(2000.0, porDefecto.getFondoInicial());
            verify(repo, times(1)).save(any(ConfiguracionTaller.class));

            // 2) diasApertura sin ningún token válido -> fallback a L-V
            ConfiguracionTaller cfgCorrupta = new ConfiguracionTaller(15.0, 35.0, 2000.0);
            cfgCorrupta.setDiasApertura("INVALIDO,OTRO");
            cfgCorrupta.setDiasCerradosEspeciales("2026-08-15,no-es-fecha, ");
            when(repo.findAll()).thenReturn(List.of(cfgCorrupta));

            Set<DayOfWeek> dias = service.obtenerDiasApertura();
            assertEquals(5, dias.size());
            assertTrue(dias.contains(DayOfWeek.MONDAY));
            assertFalse(dias.contains(DayOfWeek.SATURDAY));

            // 3) obtenerDiasCerradosEspeciales ignora fecha mal formada y conserva válida
            Set<LocalDate> cerrados = service.obtenerDiasCerradosEspeciales();
            assertEquals(Set.of(LocalDate.of(2026, 8, 15)), cerrados);

            // 4) cadena vacía en diasCerradosEspeciales devuelve conjunto vacío
            cfgCorrupta.setDiasCerradosEspeciales("   ");
            assertTrue(service.obtenerDiasCerradosEspeciales().isEmpty());
        }

        @Test
        @DisplayName("CB-05 [Ramas]: Factura.recalcularImportes cubre ramas null en los 5 parámetros usando valores por defecto")
        void cb05_FacturaRecalcularImportesRamasNull() {
            Factura factura = new Factura();
            factura.recalcularImportes(null, null, null, null, null);

            assertEquals(0.0, factura.getCosteMateriales(), 0.0001);
            assertEquals(0.0, factura.getHorasManoObra(), 0.0001);
            assertEquals(35.0, factura.getPrecioHora(), 0.0001);
            assertEquals(15.0, factura.getPorcentajeMargen(), 0.0001);
            assertEquals(21.0, factura.getPorcentajeIva(), 0.0001);
            assertEquals(0.0, factura.getTotalFactura(), 0.0001);
        }

        @Test
        @DisplayName("CB-06 [Ramas]: NotificacionService.crearYProcesarNotificacion cubre cliente null, sin email y con email")
        void cb06_NotificacionServiceCrearYProcesarRamas() {
            NotificacionClienteRepository repo = mock(NotificacionClienteRepository.class);
            when(repo.save(any(NotificacionCliente.class))).thenAnswer(inv -> inv.getArgument(0));
            NotificacionService service = new NotificacionService();
            ReflectionTestUtils.setField(service, "notificacionRepository", repo);

            // 1) cliente null -> devuelve null sin guardar
            assertNull(service.crearYProcesarNotificacion(null, null, TipoNotificacion.INFO, "Título", "Msg"));
            verifyNoInteractions(repo);

            // 2) cliente sin email pero con teléfono
            Cliente sinEmail = new Cliente("Luis", "600111222");
            NotificacionCliente n1 = service.crearYProcesarNotificacion(
                    sinEmail, null, TipoNotificacion.INFO, "Aviso", "Sin correo");
            assertNotNull(n1);

            // 3) cliente con email y reparación asociada
            Cliente conEmail = new Cliente("Ana", "600222333", "ana@mail.com", "hash");
            Vehiculo v = new Vehiculo("1234ABC", "Opel", "Corsa", 2021, conEmail);
            Reparacion rep = new Reparacion(v, null, "Frenos");
            NotificacionCliente n2 = service.crearYProcesarNotificacion(
                    conEmail, rep, TipoNotificacion.EN_PROCESO, "Inicio", "En marcha");
            assertNotNull(n2);
            verify(repo, times(2)).save(any(NotificacionCliente.class));
        }

        @Test
        @DisplayName("CB-07 [Ramas]: NotificacionService.notificarCambioEstadoCita cubre guardas y todas las ramas del switch")
        void cb07_NotificacionServiceSwitchEstadosCita() {
            NotificacionClienteRepository repo = mock(NotificacionClienteRepository.class);
            when(repo.save(any(NotificacionCliente.class))).thenAnswer(inv -> inv.getArgument(0));
            NotificacionService service = new NotificacionService();
            ReflectionTestUtils.setField(service, "notificacionRepository", repo);

            // Guardas: cita null y estado sin cambios
            service.notificarCambioEstadoCita(null, null, null);
            CitaPrevia cita = crearCita(1L, proximoLunesLaborable(), "10:00", "CONFIRMADA", 1L);
            service.notificarCambioEstadoCita(cita, "CONFIRMADA", null);
            verifyNoInteractions(repo);

            // Rama default (PENDIENTE) -> retorna sin guardar
            cita.setEstado("PENDIENTE");
            service.notificarCambioEstadoCita(cita, "CONFIRMADA", null);
            verifyNoInteractions(repo);

            // Rama CONFIRMADA
            cita.setEstado("CONFIRMADA");
            service.notificarCambioEstadoCita(cita, "PENDIENTE", null);

            // Rama RECEPCIONADA
            cita.setEstado("RECEPCIONADA");
            service.notificarCambioEstadoCita(cita, "CONFIRMADA", null);

            // Rama CANCELADA con motivo y sin motivo
            cita.setEstado("CANCELADA");
            service.notificarCambioEstadoCita(cita, "PENDIENTE", "Sin elevador disponible");
            service.notificarCambioEstadoCita(cita, "CONFIRMADA", null);

            verify(repo, times(4)).save(any(NotificacionCliente.class));
        }

        @Test
        @DisplayName("CB-08 [Ramas]: ReparacionService.actualizarEstado detiene el temporizador EN_MARCHA al finalizar")
        void cb08_ReparacionServiceDetieneTemporizadorAlFinalizar() {
            Reparacion rep = crearReparacionConMecanico(1L, EstadoReparacion.EN_PROCESO);
            rep.setEstadoTemporizador("EN_MARCHA");
            rep.setInicioTemporizador(LocalDateTime.now().minusMinutes(30));
            rep.setSegundosAcumuladosTemporizador(0L);

            ReparacionService service = crearReparacionServiceBasico(rep, true);
            var dto = service.actualizarEstado(1L, "FINALIZADA");

            assertEquals("FINALIZADA", dto.getEstado());
            assertEquals("DETENIDO", rep.getEstadoTemporizador());
            assertNull(rep.getInicioTemporizador());
            assertTrue(rep.getSegundosAcumuladosTemporizador() >= 1800L);
            assertTrue(rep.getHorasTrabajoMecanico() >= 0.5);
        }
    }

    // =========================================================================
    // 2. COBERTURA DE CONDICIONES / MC/DC — CB-09 a CB-14
    // =========================================================================
    @Nested
    @DisplayName("2. Cobertura de Condiciones / MC/DC")
    class CoberturaCondicionesMCDC {

        @Test
        @DisplayName("CB-09 [MC/DC]: PresupuestoReparacion.estaCaducado evalúa todas las condiciones independientes")
        void cb09_McdcPresupuestoEstaCaducado() {
            PresupuestoReparacion p = new PresupuestoReparacion();
            // Condición 1 falsa: fechaValidez == null
            p.setFechaValidez(null);
            p.setEstado("PENDIENTE_ACEPTACION");
            assertFalse(p.estaCaducado());

            // Condición 2 falsa: fechaValidez futura (hoy + 5)
            p.setFechaValidez(LocalDate.now().plusDays(5));
            p.setEstado("PENDIENTE_ACEPTACION");
            assertFalse(p.estaCaducado());

            // Condición 3 falsa: estado != PENDIENTE_ACEPTACION aunque fecha pasada
            p.setFechaValidez(LocalDate.now().minusDays(2));
            p.setEstado("ACEPTADO");
            assertFalse(p.estaCaducado());

            // Todas verdaderas: fecha pasada + PENDIENTE_ACEPTACION
            p.setEstado("PENDIENTE_ACEPTACION");
            assertTrue(p.estaCaducado());
        }

        @Test
        @DisplayName("CB-10 [MC/DC]: CitaPreviaService.esDiaLaborable evalúa las 4 combinaciones de apertura, festivo y cierre")
        void cb10_McdcCitaPreviaEsDiaLaborable() {
            LocalDate lunes = proximoLunesLaborable();
            LocalDate festivo = proximoFestivoEntreSemana();

            ConfiguracionTallerRepository cfgRepo = mock(ConfiguracionTallerRepository.class);
            ConfiguracionTaller cfg = new ConfiguracionTaller(15.0, 35.0, 2000.0);
            cfg.setDiasApertura("LUNES,MARTES,MIERCOLES,JUEVES,VIERNES");
            cfg.setDiasCerradosEspeciales(lunes.plusWeeks(1).toString());
            cfg.setCerrarFestivosNacionales(true);
            when(cfgRepo.findAll()).thenReturn(List.of(cfg));

            ConfiguracionTallerService cfgService = new ConfiguracionTallerService();
            ReflectionTestUtils.setField(cfgService, "configuracionRepository", cfgRepo);

            CitaPreviaService citaService = new CitaPreviaService();
            ReflectionTestUtils.setField(citaService, "configuracionTallerService", cfgService);

            // 1) Todas verdaderas -> true
            assertTrue(citaService.esDiaLaborable(lunes));
            // 2) Falla día semana abierto (sábado) -> false
            assertFalse(citaService.esDiaLaborable(lunes.plusDays(5)));
            // 3) Falla !esFestivoAplicable (festivo nacional entre semana) -> false
            assertFalse(citaService.esDiaLaborable(festivo));
            // 4) Falla !esDiaCerradoEspecial (cierre puntual) -> false
            assertFalse(citaService.esDiaLaborable(lunes.plusWeeks(1)));
        }

        @Test
        @DisplayName("CB-11 [MC/DC]: CitaPreviaService.esFestivoAplicable evalúa configuración null, desactivada y activada")
        void cb11_McdcEsFestivoAplicable() {
            LocalDate festivo = proximoFestivoEntreSemana();
            LocalDate lunes = proximoLunesLaborable();

            // 1) configuracionTallerService == null -> aplica festivos por defecto
            CitaPreviaService sinCfg = new CitaPreviaService();
            assertTrue(sinCfg.esFestivoAplicable(festivo));
            assertFalse(sinCfg.esFestivoAplicable(lunes));

            // 2) configuracionTallerService con cerrarFestivosNacionales = false -> siempre false
            ConfiguracionTallerRepository cfgRepo = mock(ConfiguracionTallerRepository.class);
            ConfiguracionTaller cfg = new ConfiguracionTaller(15.0, 35.0, 2000.0);
            cfg.setCerrarFestivosNacionales(false);
            when(cfgRepo.findAll()).thenReturn(List.of(cfg));

            ConfiguracionTallerService cfgService = new ConfiguracionTallerService();
            ReflectionTestUtils.setField(cfgService, "configuracionRepository", cfgRepo);

            CitaPreviaService conCfg = new CitaPreviaService();
            ReflectionTestUtils.setField(conCfg, "configuracionTallerService", cfgService);
            assertFalse(conCfg.esFestivoAplicable(festivo));

            // 3) cerrarFestivosNacionales = true -> evalúa esFestivo(fecha)
            cfg.setCerrarFestivosNacionales(true);
            assertTrue(conCfg.esFestivoAplicable(festivo));
            assertFalse(conCfg.esFestivoAplicable(lunes));
        }

        @Test
        @DisplayName("CB-12 [MC/DC]: CitaPreviaService.calcularNivelColor cubre VERDE (4/8), AMARILLO (5/8) y ROJO (8/8)")
        void cb12_NivelOcupacionVerdeAmarilloRojo() {
            LocalDate lunes = proximoLunesLaborable();
            CitaPreviaRepository citaRepo = mock(CitaPreviaRepository.class);
            CitaPreviaService service = new CitaPreviaService();
            ReflectionTestUtils.setField(service, "citaRepository", citaRepo);

            // 4 citas (50% < 60%) -> VERDE
            when(citaRepo.findByFechaOrderByFranjaHorariaAsc(lunes)).thenReturn(List.of(
                    crearCita(1L, lunes, "09:00", "CONFIRMADA", 1L),
                    crearCita(2L, lunes, "09:00", "CONFIRMADA", 2L),
                    crearCita(3L, lunes, "10:00", "CONFIRMADA", 3L),
                    crearCita(4L, lunes, "10:00", "CONFIRMADA", 4L)
            ));
            assertEquals("VERDE", service.obtenerDisponibilidadDia(lunes).get("nivelOcupacion"));

            // 5 citas (62.5% >= 60%) -> AMARILLO
            when(citaRepo.findByFechaOrderByFranjaHorariaAsc(lunes)).thenReturn(List.of(
                    crearCita(1L, lunes, "09:00", "CONFIRMADA", 1L),
                    crearCita(2L, lunes, "09:00", "CONFIRMADA", 2L),
                    crearCita(3L, lunes, "10:00", "CONFIRMADA", 3L),
                    crearCita(4L, lunes, "10:00", "CONFIRMADA", 4L),
                    crearCita(5L, lunes, "11:00", "CONFIRMADA", 5L)
            ));
            assertEquals("AMARILLO", service.obtenerDisponibilidadDia(lunes).get("nivelOcupacion"));

            // 8 citas (100%) -> ROJO
            when(citaRepo.findByFechaOrderByFranjaHorariaAsc(lunes)).thenReturn(List.of(
                    crearCita(1L, lunes, "09:00", "CONFIRMADA", 1L),
                    crearCita(2L, lunes, "09:00", "CONFIRMADA", 2L),
                    crearCita(3L, lunes, "10:00", "CONFIRMADA", 3L),
                    crearCita(4L, lunes, "10:00", "CONFIRMADA", 4L),
                    crearCita(5L, lunes, "11:00", "CONFIRMADA", 5L),
                    crearCita(6L, lunes, "11:00", "CONFIRMADA", 6L),
                    crearCita(7L, lunes, "12:00", "CONFIRMADA", 7L),
                    crearCita(8L, lunes, "12:00", "CONFIRMADA", 8L)
            ));
            assertEquals("ROJO", service.obtenerDisponibilidadDia(lunes).get("nivelOcupacion"));
        }

        @Test
        @DisplayName("CB-13 [MC/DC]: RecuperacionPasswordService.solicitarCodigo cubre ramas SMTP (desarrollo, envío, sin from y error)")
        void cb13_McdcRecuperacionPasswordSmtp() {
            ClienteRepository cliRepo = mock(ClienteRepository.class);
            Cliente cli = new Cliente("Marta", "611000111", "marta@mail.com", "hash");
            when(cliRepo.findByEmail("marta@mail.com")).thenReturn(Optional.of(cli));

            RecuperacionPasswordService service = new RecuperacionPasswordService();
            ReflectionTestUtils.setField(service, "clienteRepository", cliRepo);

            // 1) Modo desarrollo (mailSender null, mailHost null)
            assertDoesNotThrow(() -> service.solicitarCodigo("marta@mail.com"));

            // 2) SMTP configurado con mailSender, mailHost y mailUsername
            JavaMailSender mailSender = mock(JavaMailSender.class);
            ReflectionTestUtils.setField(service, "mailSender", mailSender);
            ReflectionTestUtils.setField(service, "mailHost", "smtp.motorflow.es");
            ReflectionTestUtils.setField(service, "mailUsername", "soporte@motorflow.es");

            service.solicitarCodigo("marta@mail.com");
            verify(mailSender, times(1)).send(any(SimpleMailMessage.class));

            // 3) SMTP configurado sin mailUsername (rama mailUsername == blank)
            ReflectionTestUtils.setField(service, "mailUsername", "");
            service.solicitarCodigo("marta@mail.com");
            verify(mailSender, times(2)).send(any(SimpleMailMessage.class));

            // 4) Excepción lanzada por JavaMailSender -> IllegalStateException controlada
            doThrow(new RuntimeException("SMTP timeout")).when(mailSender).send(any(SimpleMailMessage.class));
            assertThrows(IllegalStateException.class, () -> service.solicitarCodigo("marta@mail.com"));
        }

        @Test
        @DisplayName("CB-14 [MC/DC]: ReparacionService.actualizarEstado cubre guardas de mecánico nulo, sin presupuesto y no aceptado")
        void cb14_McdcReparacionGuardasPrevias() {
            // 1) Sin mecánico asignado al intentar pasar a EN_PROCESO
            Reparacion sinMecanico = crearReparacionConMecanico(1L, EstadoReparacion.PENDIENTE);
            sinMecanico.setMecanico(null);
            ReparacionService s1 = crearReparacionServiceBasico(sinMecanico, true);
            assertThrows(IllegalArgumentException.class, () -> s1.actualizarEstado(1L, "EN_PROCESO"));

            // 2) Con mecánico pero sin presupuesto generado (optPres.isEmpty())
            Reparacion sinPres = crearReparacionConMecanico(2L, EstadoReparacion.PENDIENTE);
            ReparacionService s2 = crearReparacionServiceBasico(sinPres, false);
            assertThrows(IllegalArgumentException.class, () -> s2.actualizarEstado(2L, "EN_PROCESO"));

            // 3) Con presupuesto existente pero en estado PENDIENTE_ACEPTACION
            Reparacion presPendiente = crearReparacionConMecanico(3L, EstadoReparacion.PENDIENTE);
            ReparacionRepository repRepo = mock(ReparacionRepository.class);
            PresupuestoReparacionRepository presRepo = mock(PresupuestoReparacionRepository.class);
            when(repRepo.findById(3L)).thenReturn(Optional.of(presPendiente));
            PresupuestoReparacion pres = new PresupuestoReparacion(
                    "PRES-3", presPendiente, "Diagnóstico", LocalDate.now().plusDays(15), 15.0, 21.0);
            pres.setEstado("PENDIENTE_ACEPTACION");
            when(presRepo.findByReparacionId(3L)).thenReturn(Optional.of(pres));

            ReparacionService s3 = new ReparacionService();
            ReflectionTestUtils.setField(s3, "reparacionRepository", repRepo);
            ReflectionTestUtils.setField(s3, "presupuestoRepository", presRepo);
            assertThrows(IllegalArgumentException.class, () -> s3.actualizarEstado(3L, "EN_PROCESO"));
        }
    }

    // =========================================================================
    // 3. COBERTURA DE CAMINOS INDEPENDIENTES — CB-15 a CB-20
    // =========================================================================
    @Nested
    @DisplayName("3. Cobertura de Caminos Independientes (Complejidad Ciclomática)")
    class CoberturaCaminosIndependientes {

        @Test
        @DisplayName("CB-15 [Caminos]: RecuperacionPasswordService.solicitarCodigo recorre todos los caminos de validación")
        void cb15_CaminosSolicitarCodigo() {
            ClienteRepository cliRepo = mock(ClienteRepository.class);
            RecuperacionPasswordService service = new RecuperacionPasswordService();
            ReflectionTestUtils.setField(service, "clienteRepository", cliRepo);

            // Camino 1: email nulo / en blanco
            assertThrows(IllegalArgumentException.class, () -> service.solicitarCodigo(null));
            assertThrows(IllegalArgumentException.class, () -> service.solicitarCodigo("   "));

            // Camino 2: email no encontrado
            when(cliRepo.findByEmail("noexiste@mail.com")).thenReturn(Optional.empty());
            assertThrows(IllegalArgumentException.class, () -> service.solicitarCodigo("noexiste@mail.com"));

            // Camino 3: cliente presencial sin cuenta (!tieneCuenta())
            Cliente presencial = new Cliente("Pepe", "600999888");
            when(cliRepo.findByEmail("pepe@mail.com")).thenReturn(Optional.of(presencial));
            assertThrows(IllegalArgumentException.class, () -> service.solicitarCodigo("pepe@mail.com"));

            // Camino 4: cliente con cuenta válida
            Cliente conCuenta = new Cliente("Lucía", "600777666", "lucia@mail.com", "hash");
            when(cliRepo.findByEmail("lucia@mail.com")).thenReturn(Optional.of(conCuenta));
            assertDoesNotThrow(() -> service.solicitarCodigo("  LUCIA@mail.com "));
        }

        @Test
        @DisplayName("CB-16 [Caminos]: RecuperacionPasswordService verificarCodigo y restablecerPassword (incluyendo expiración)")
        @SuppressWarnings("unchecked")
        void cb16_CaminosVerificarYRestablecerPassword() {
            ClienteRepository cliRepo = mock(ClienteRepository.class);
            Cliente cli = new Cliente("Lucía", "600777666", "lucia@mail.com", "hashAntiguo");
            when(cliRepo.findByEmail("lucia@mail.com")).thenReturn(Optional.of(cli));
            when(cliRepo.save(any(Cliente.class))).thenAnswer(inv -> inv.getArgument(0));

            PasswordSecurityService passwordService = new PasswordSecurityService();
            RecuperacionPasswordService service = new RecuperacionPasswordService();
            ReflectionTestUtils.setField(service, "clienteRepository", cliRepo);
            ReflectionTestUtils.setField(service, "passwordSecurityService", passwordService);

            // Camino 1: email / código nulos o vacíos
            assertThrows(IllegalArgumentException.class, () -> service.verificarCodigo("  ", "123456"));
            assertThrows(IllegalArgumentException.class, () -> service.verificarCodigo("lucia@mail.com", ""));

            // Camino 2: sin solicitud previa activa
            assertThrows(IllegalArgumentException.class, () -> service.verificarCodigo("lucia@mail.com", "123456"));

            // Solicitar código válido y obtener referencia interna
            service.solicitarCodigo("lucia@mail.com");
            Map<String, Object> mapa = (Map<String, Object>) ReflectionTestUtils.getField(service, "codigosPendientes");
            assertNotNull(mapa);
            Object info = mapa.get("lucia@mail.com");
            String codigoReal = (String) ReflectionTestUtils.getField(info, "codigo");

            // Camino 3: código incorrecto
            assertThrows(IllegalArgumentException.class, () -> service.verificarCodigo("lucia@mail.com", "000000"));

            // Camino 4: código expirado -> lanza excepción y limpia el mapa
            ReflectionTestUtils.setField(info, "expiracion", LocalDateTime.now().minusMinutes(1));
            assertThrows(IllegalArgumentException.class, () -> service.verificarCodigo("lucia@mail.com", codigoReal));
            assertFalse(mapa.containsKey("lucia@mail.com"));

            // Solicitar nuevo código para restablecer
            service.solicitarCodigo("lucia@mail.com");
            Object nuevoInfo = mapa.get("lucia@mail.com");
            String nuevoCodigo = (String) ReflectionTestUtils.getField(nuevoInfo, "codigo");

            // Camino 5: contraseñas no coinciden
            assertThrows(IllegalArgumentException.class, () ->
                    service.restablecerPassword("lucia@mail.com", nuevoCodigo, "NuevaClave2026", "Distinta2026"));

            // Camino 6: restablecimiento exitoso -> guarda hash BCrypt y elimina código usado
            service.restablecerPassword("lucia@mail.com", nuevoCodigo, "NuevaClave2026", "NuevaClave2026");
            assertTrue(passwordService.estaHasheada(cli.getPassword()));
            assertTrue(passwordService.coincide("NuevaClave2026", cli.getPassword()));
            assertFalse(mapa.containsKey("lucia@mail.com"));
        }

        @Test
        @DisplayName("CB-17 [Caminos]: CitaPreviaService.obtenerDisponibilidadDia recorre los 6 caminos de motivoBloqueo")
        void cb17_CaminosMotivoBloqueoDisponibilidadDia() {
            LocalDate lunes = proximoLunesLaborable();
            LocalDate fechaEspecial = lunes.plusWeeks(1);
            LocalDate festivo = proximoFestivoEntreSemana();

            ConfiguracionTallerRepository cfgRepo = mock(ConfiguracionTallerRepository.class);
            ConfiguracionTaller cfg = new ConfiguracionTaller(15.0, 35.0, 2000.0);
            cfg.setDiasApertura("LUNES,MARTES,MIERCOLES,JUEVES,VIERNES");
            cfg.setDiasCerradosEspeciales(fechaEspecial.toString());
            cfg.setCerrarFestivosNacionales(true);
            when(cfgRepo.findAll()).thenReturn(List.of(cfg));

            ConfiguracionTallerService cfgService = new ConfiguracionTallerService();
            ReflectionTestUtils.setField(cfgService, "configuracionRepository", cfgRepo);

            CitaPreviaRepository citaRepo = mock(CitaPreviaRepository.class);
            when(citaRepo.findByFechaOrderByFranjaHorariaAsc(any(LocalDate.class))).thenReturn(List.of());

            CitaPreviaService service = new CitaPreviaService();
            ReflectionTestUtils.setField(service, "citaRepository", citaRepo);
            ReflectionTestUtils.setField(service, "configuracionTallerService", cfgService);

            // Camino 1: fecha pasada
            Map<String, Object> pasada = service.obtenerDisponibilidadDia(LocalDate.now().minusDays(1));
            assertEquals(false, pasada.get("habilitado"));
            assertTrue(pasada.get("motivoBloqueo").toString().contains("pasadas"));

            // Camino 2: cierre especial
            Map<String, Object> especial = service.obtenerDisponibilidadDia(fechaEspecial);
            assertEquals(false, especial.get("habilitado"));
            assertTrue(especial.get("motivoBloqueo").toString().contains("cierre programado"));

            // Camino 3: día semanal cerrado (sábado)
            Map<String, Object> sabado = service.obtenerDisponibilidadDia(lunes.plusDays(5));
            assertEquals(false, sabado.get("habilitado"));
            assertTrue(sabado.get("motivoBloqueo").toString().contains("día de la semana"));

            // Camino 4: festivo oficial
            Map<String, Object> fest = service.obtenerDisponibilidadDia(festivo);
            assertEquals(false, fest.get("habilitado"));
            assertTrue(fest.get("motivoBloqueo").toString().contains("festivo"));

            // Camino 5: día completo (8 activas + 1 CANCELADA que no cuenta)
            List<CitaPrevia> completas = new ArrayList<>();
            for (int i = 1; i <= 8; i++) {
                completas.add(crearCita((long) i, lunes, "09:00", "CONFIRMADA", (long) i));
            }
            completas.add(crearCita(99L, lunes, "10:00", "CANCELADA", 99L));
            when(citaRepo.findByFechaOrderByFranjaHorariaAsc(lunes)).thenReturn(completas);
            Map<String, Object> lleno = service.obtenerDisponibilidadDia(lunes);
            assertEquals(8, lleno.get("ocupadasDia"));
            assertEquals(false, lleno.get("habilitado"));
            assertTrue(lleno.get("motivoBloqueo").toString().contains("Capacidad máxima superada"));

            // Camino 6: día habilitado con solo 1 cita CANCELADA (0 activas)
            when(citaRepo.findByFechaOrderByFranjaHorariaAsc(lunes))
                    .thenReturn(List.of(crearCita(99L, lunes, "10:00", "CANCELADA", 99L)));
            Map<String, Object> libre = service.obtenerDisponibilidadDia(lunes);
            assertEquals(0, libre.get("ocupadasDia"));
            assertEquals(true, libre.get("habilitado"));
            assertNull(libre.get("motivoBloqueo"));
        }

        @Test
        @DisplayName("CB-18 [Caminos]: CitaPreviaService.cambiarEstadoCita recorre errores, reactivación con/sin cupo y notificación")
        void cb18_CaminosCambiarEstadoCita() {
            LocalDate lunes = proximoLunesLaborable();
            CitaPreviaRepository citaRepo = mock(CitaPreviaRepository.class);
            NotificacionService notifService = mock(NotificacionService.class);
            CitaPreviaService service = new CitaPreviaService();
            ReflectionTestUtils.setField(service, "citaRepository", citaRepo);
            ReflectionTestUtils.setField(service, "notificacionService", notifService);

            when(citaRepo.findById(999L)).thenReturn(Optional.empty());
            assertThrows(IllegalArgumentException.class, () -> service.cambiarEstadoCita(999L, "CONFIRMADA"));

            CitaPrevia cita = crearCita(1L, lunes, "10:00", "CANCELADA", 1L);
            cita.setEmailContacto("cli@mail.com");
            when(citaRepo.findById(1L)).thenReturn(Optional.of(cita));
            when(citaRepo.save(any(CitaPrevia.class))).thenAnswer(inv -> inv.getArgument(0));

            // Estado vacío / inválido
            assertThrows(IllegalArgumentException.class, () -> service.cambiarEstadoCita(1L, " "));
            assertThrows(IllegalArgumentException.class, () -> service.cambiarEstadoCita(1L, "INVENTADO"));

            // Reactivación bloqueada si ya hay 8 citas activas
            List<CitaPrevia> ocho = new ArrayList<>();
            for (int i = 10; i < 18; i++) {
                ocho.add(crearCita((long) i, lunes, "09:00", "CONFIRMADA", (long) i));
            }
            when(citaRepo.findByFechaOrderByFranjaHorariaAsc(lunes)).thenReturn(ocho);
            assertThrows(IllegalStateException.class, () -> service.cambiarEstadoCita(1L, "CONFIRMADA"));

            // Reactivación permitida con cupo libre -> cambia estado y notifica
            when(citaRepo.findByFechaOrderByFranjaHorariaAsc(lunes)).thenReturn(List.of());
            Map<String, Object> reactivada = service.cambiarEstadoCita(1L, "CONFIRMADA", "Hueco liberado");
            assertEquals("CONFIRMADA", reactivada.get("estado"));
            assertEquals(true, reactivada.get("notificacionEnviada"));
            verify(notifService, times(1)).notificarCambioEstadoCita(cita, "CANCELADA", "Hueco liberado");
        }

        @Test
        @DisplayName("CB-19 [Caminos]: CitaPreviaService.crearCita recorre caminos de resolución de vehículo/cliente y cita duplicada")
        void cb19_CaminosResolucionVehiculoYDuplicada() {
            LocalDate lunes = proximoLunesLaborable();
            CitaPreviaRepository citaRepo = mock(CitaPreviaRepository.class);
            VehiculoRepository vehiculoRepo = mock(VehiculoRepository.class);
            ClienteRepository clienteRepo = mock(ClienteRepository.class);

            CitaPreviaService service = new CitaPreviaService();
            ReflectionTestUtils.setField(service, "citaRepository", citaRepo);
            ReflectionTestUtils.setField(service, "vehiculoRepository", vehiculoRepo);
            ReflectionTestUtils.setField(service, "clienteRepository", clienteRepo);

            // Camino 1: vehiculoId inexistente
            when(vehiculoRepo.findById(999L)).thenReturn(Optional.empty());
            assertThrows(IllegalArgumentException.class, () -> service.crearCita(
                    null, 999L, null, null, null, null, null, lunes, "09:00", "Revisión", "", "CONFIRMADA"));

            // Camino 2: ni vehiculoId ni matriculaManual
            assertThrows(IllegalArgumentException.class, () -> service.crearCita(
                    null, null, "  ", null, null, null, null, lunes, "09:00", "Revisión", "", "CONFIRMADA"));

            // Camino 3: matriculaManual nueva sin clienteId ni teléfono
            when(vehiculoRepo.findByMatricula("7777KKK")).thenReturn(Optional.empty());
            assertThrows(IllegalArgumentException.class, () -> service.crearCita(
                    null, null, "7777kkk", "Ana", null, null, null, lunes, "09:00", "Revisión", "", "CONFIRMADA"));

            // Camino 4: matriculaManual nueva con teléfono nuevo -> crea Cliente y Vehiculo automáticamente
            when(clienteRepo.findByTelefono("655111222")).thenReturn(Optional.empty());
            when(clienteRepo.save(any(Cliente.class))).thenAnswer(inv -> {
                Cliente c = inv.getArgument(0);
                c.setId(50L);
                return c;
            });
            when(vehiculoRepo.save(any(Vehiculo.class))).thenAnswer(inv -> {
                Vehiculo v = inv.getArgument(0);
                v.setId(60L);
                return v;
            });
            when(citaRepo.findByFechaOrderByFranjaHorariaAsc(lunes)).thenReturn(List.of());
            when(citaRepo.findByCodigoCita(anyString())).thenReturn(Optional.empty());
            when(citaRepo.save(any(CitaPrevia.class))).thenAnswer(inv -> inv.getArgument(0));

            Map<String, Object> creada = service.crearCita(
                    null, null, "7777kkk", "Ana López", "655111222", "Seat", "Leon",
                    lunes, "09:00", "Cambio filtros", "", "CONFIRMADA");
            assertEquals("7777KKK", creada.get("matriculaVehiculo"));
            verify(clienteRepo, times(1)).save(any(Cliente.class));
            verify(vehiculoRepo, times(1)).save(any(Vehiculo.class));

            // Camino 5: misma matrícula ya tiene cita activa en misma fecha y franja -> rechaza duplicada
            Vehiculo vExistente = crearVehiculo(60L, "7777KKK");
            when(vehiculoRepo.findByMatricula("7777KKK")).thenReturn(Optional.of(vExistente));
            when(citaRepo.findByFechaOrderByFranjaHorariaAsc(lunes))
                    .thenReturn(List.of(crearCita(1L, lunes, "09:00", "CONFIRMADA", 60L)));

            assertThrows(IllegalArgumentException.class, () -> service.crearCita(
                    null, null, "7777KKK", null, null, null, null,
                    lunes, "09:00", "Revisión", "", "CONFIRMADA"));
        }

        @Test
        @DisplayName("CB-20 [Caminos]: ReparacionService.validarTransicionEstado recorre todas las ramas de decisión")
        void cb20_CaminosValidarTransicionEstado() {
            // 1) Desde ENTREGADA -> bloquea todo
            ReparacionService sEnt = crearReparacionServiceBasico(crearReparacionConMecanico(1L, EstadoReparacion.ENTREGADA), true);
            assertThrows(IllegalArgumentException.class, () -> sEnt.actualizarEstado(1L, "CANCELADA"));

            // 2) Desde CANCELADA -> bloquea todo
            ReparacionService sCanc = crearReparacionServiceBasico(crearReparacionConMecanico(2L, EstadoReparacion.CANCELADA), true);
            assertThrows(IllegalArgumentException.class, () -> sCanc.actualizarEstado(2L, "PENDIENTE"));

            // 3) Hacia CANCELADA desde FINALIZADA y CONFIRMADA -> bloquea
            ReparacionService sFin = crearReparacionServiceBasico(crearReparacionConMecanico(3L, EstadoReparacion.FINALIZADA), true);
            assertThrows(IllegalArgumentException.class, () -> sFin.actualizarEstado(3L, "CANCELADA"));

            ReparacionService sConf = crearReparacionServiceBasico(crearReparacionConMecanico(4L, EstadoReparacion.CONFIRMADA), true);
            assertThrows(IllegalArgumentException.class, () -> sConf.actualizarEstado(4L, "CANCELADA"));

            // 4) Retroceso (CONFIRMADA -> FINALIZADA)
            assertThrows(IllegalArgumentException.class, () -> sConf.actualizarEstado(4L, "FINALIZADA"));

            // 5) Saltos desde PENDIENTE -> FINALIZADA, CONFIRMADA, ENTREGADA
            ReparacionService sPend = crearReparacionServiceBasico(crearReparacionConMecanico(5L, EstadoReparacion.PENDIENTE), true);
            assertThrows(IllegalArgumentException.class, () -> sPend.actualizarEstado(5L, "FINALIZADA"));
            assertThrows(IllegalArgumentException.class, () -> sPend.actualizarEstado(5L, "CONFIRMADA"));
            assertThrows(IllegalArgumentException.class, () -> sPend.actualizarEstado(5L, "ENTREGADA"));

            // 6) Saltos desde EN_PROCESO -> CONFIRMADA, ENTREGADA
            ReparacionService sProc = crearReparacionServiceBasico(crearReparacionConMecanico(6L, EstadoReparacion.EN_PROCESO), true);
            assertThrows(IllegalArgumentException.class, () -> sProc.actualizarEstado(6L, "CONFIRMADA"));
            assertThrows(IllegalArgumentException.class, () -> sProc.actualizarEstado(6L, "ENTREGADA"));

            // 7) Salto desde FINALIZADA -> ENTREGADA
            assertThrows(IllegalArgumentException.class, () -> sFin.actualizarEstado(3L, "ENTREGADA"));

            // 8) Transición válida normal: PENDIENTE -> EN_PROCESO
            assertEquals("EN_PROCESO", sPend.actualizarEstado(5L, "EN_PROCESO").getEstado());
        }
    }

    // =========================================================================
    // 4. COBERTURA DE BUCLES (0, 1 Y N ITERACIONES) — CB-21 a CB-24
    // =========================================================================
    @Nested
    @DisplayName("4. Cobertura de Bucles (0, 1 y N iteraciones)")
    class CoberturaBucles {

        @Test
        @DisplayName("CB-21 [Bucles]: PresupuestoReparacion.recalcularTotales con 0, 1 y 3 líneas mixtas")
        void cb21_BuclePresupuestoRecalcularTotales() {
            // 0 iteraciones (lista vacía)
            PresupuestoReparacion pCero = new PresupuestoReparacion(
                    "P-0", new Reparacion(), "Vacío", LocalDate.now().plusDays(10), 15.0, 21.0);
            pCero.recalcularTotales();
            assertEquals(0.0, pCero.getSubtotalBase(), 0.0001);
            assertEquals(0.0, pCero.getTotalPresupuesto(), 0.0001);

            // 1 iteración (1 línea PIEZA)
            PresupuestoReparacion pUno = new PresupuestoReparacion(
                    "P-1", new Reparacion(), "1 línea", LocalDate.now().plusDays(10), 15.0, 21.0);
            pUno.getLineas().add(new LineaPresupuesto(pUno, "PIEZA", "Filtro", 2.0, 25.0, 1L));
            pUno.recalcularTotales();
            assertEquals(50.0, pUno.getSubtotalPiezas(), 0.0001);
            assertEquals(0.0, pUno.getSubtotalManoObra(), 0.0001);
            assertEquals(69.58, pUno.getTotalPresupuesto(), 0.0001);

            // N iteraciones (3 líneas: 2 PIEZA + 1 MANO_OBRA)
            PresupuestoReparacion pTres = new PresupuestoReparacion(
                    "P-3", new Reparacion(), "3 líneas", LocalDate.now().plusDays(10), 15.0, 21.0);
            pTres.getLineas().add(new LineaPresupuesto(pTres, "PIEZA", "Aceite", 1.0, 40.0, 2L));
            pTres.getLineas().add(new LineaPresupuesto(pTres, "PIEZA", "Bujías", 4.0, 15.0, 3L));
            pTres.getLineas().add(new LineaPresupuesto(pTres, "MANO_OBRA", "Instalación", 2.0, 35.0, null));
            pTres.recalcularTotales();
            assertEquals(100.0, pTres.getSubtotalPiezas(), 0.0001);
            assertEquals(70.0, pTres.getSubtotalManoObra(), 0.0001);
            assertEquals(170.0, pTres.getSubtotalBase(), 0.0001);
            assertEquals(236.56, pTres.getTotalPresupuesto(), 0.0001);
        }

        @Test
        @DisplayName("CB-22 [Bucles]: CitaPreviaService.obtenerCalendarioTaller cubre bucle de 1 día, 3 días con filtro y mes completo")
        @SuppressWarnings("unchecked")
        void cb22_BucleCalendarioTaller1Dia3DiasYMesCompleto() {
            LocalDate lunes = proximoLunesLaborable();
            CitaPreviaRepository citaRepo = mock(CitaPreviaRepository.class);
            CitaPreviaService service = new CitaPreviaService();
            ReflectionTestUtils.setField(service, "citaRepository", citaRepo);

            CitaPrevia c1 = crearCita(1L, lunes, "09:00", "CONFIRMADA", 1L);
            CitaPrevia c2 = crearCita(2L, lunes.plusDays(1), "10:00", "PENDIENTE", 2L);
            when(citaRepo.findByFechaBetweenOrderByFechaAscFranjaHorariaAsc(any(LocalDate.class), any(LocalDate.class)))
                    .thenReturn(List.of(c1, c2));
            when(citaRepo.findAll()).thenReturn(List.of(c1, c2));

            // 1 día exacto (desde == hasta)
            Map<String, Object> calUnDia = service.obtenerCalendarioTaller(lunes, lunes, "TODOS");
            Map<String, Object> resumen1 = (Map<String, Object>) calUnDia.get("resumenDias");
            assertEquals(1, resumen1.size());
            assertEquals(2, ((List<?>) calUnDia.get("citas")).size());

            // 3 días con filtro de estado "CONFIRMADA"
            Map<String, Object> calTresDias = service.obtenerCalendarioTaller(lunes, lunes.plusDays(2), "CONFIRMADA");
            Map<String, Object> resumen3 = (Map<String, Object>) calTresDias.get("resumenDias");
            assertEquals(3, resumen3.size());
            assertEquals(1, ((List<?>) calTresDias.get("citas")).size());

            // Rango por defecto (desde == null, hasta == null) -> mes completo
            Map<String, Object> calMes = service.obtenerCalendarioTaller(null, null, null);
            Map<String, Object> resumenMes = (Map<String, Object>) calMes.get("resumenDias");
            assertEquals(LocalDate.now().lengthOfMonth(), resumenMes.size());
        }

        @Test
        @DisplayName("CB-23 [Bucles]: ConfiguracionTallerService bucles de días y fechas con 0, 1 y N elementos desordenados")
        void cb23_BucleDiasYCierresCeroUnoYN() {
            ConfiguracionTallerRepository repo = mock(ConfiguracionTallerRepository.class);
            ConfiguracionTallerService service = new ConfiguracionTallerService();
            ReflectionTestUtils.setField(service, "configuracionRepository", repo);
            when(repo.findAll()).thenReturn(List.of(new ConfiguracionTaller(15.0, 35.0, 2000.0)));
            when(repo.save(any(ConfiguracionTaller.class))).thenAnswer(inv -> inv.getArgument(0));

            // 0 fechas de cierre + 1 día de apertura
            ConfiguracionTaller cfg0 = service.actualizarConfiguracionCompleta(
                    null, null, null, List.of("LUNES"), List.of(), null);
            assertEquals("LUNES", cfg0.getDiasApertura());
            assertEquals("", cfg0.getDiasCerradosEspeciales());

            // N elementos con espacios en blanco, duplicados y desordenados
            ConfiguracionTaller cfgN = service.actualizarConfiguracionCompleta(
                    null, null, null,
                    Arrays.asList(" ", "VIERNES", "MARTES", "martes", "LUNES"),
                    Arrays.asList(" ", "2026-12-31", "2026-08-01", "2026-08-01"),
                    true
            );
            assertEquals("LUNES,MARTES,VIERNES", cfgN.getDiasApertura());
            assertEquals("2026-08-01,2026-12-31", cfgN.getDiasCerradosEspeciales());
        }

        @Test
        @DisplayName("CB-24 [Bucles]: PasswordSecurityService.validarFortaleza recorre bucle carácter a carácter en posiciones límite")
        void cb24_BucleValidarFortalezaCaracterACaracter() {
            PasswordSecurityService service = new PasswordSecurityService();

            // Letra y dígito al inicio, resto símbolos
            assertDoesNotThrow(() -> service.validarFortaleza("a1------"));
            // Letra y dígito al final, inicio símbolos
            assertDoesNotThrow(() -> service.validarFortaleza("------1a"));
            // Combinación con mayúsculas, símbolos y dígitos
            assertDoesNotThrow(() -> service.validarFortaleza("Aa!@#123"));
            // Solo símbolos sin letras ni dígitos -> rechazada tras recorrer todo el bucle
            assertThrows(IllegalArgumentException.class, () -> service.validarFortaleza("!@#$%^&*"));
        }
    }
}
