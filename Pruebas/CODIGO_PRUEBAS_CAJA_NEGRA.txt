package com.taller;

import com.taller.controllers.ConfiguracionTallerController;
import com.taller.models.*;
import com.taller.repositories.*;
import com.taller.security.AuthSecurityInterceptor;
import com.taller.security.TokenSessionService;
import com.taller.services.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.MonthDay;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * ============================================================================
 * PRUEBAS FUNCIONALES DE CAJA NEGRA DEL SISTEMA MOTORFLOW
 * ============================================================================
 * Suite diseñada a partir de requisitos e Historias de Usuario sin depender
 * de la implementación interna, aplicando técnicas formales:
 * - Análisis de Valores Límite (AVL) [CN-01 a CN-16]
 * - Partición de Equivalencia (PE) [CN-17 a CN-22]
 * - Tabla de Decisión RBAC sobre API REST con MockMvc [CN-23 a CN-28]
 * - Transición de Estados de Reparación [CN-29 a CN-31]
 * - Verificación Funcional de Facturación [CN-32]
 */
public class PruebasCajaNegraTest {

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

    private static LocalDate proximoFestivoNavidad() {
        int anio = LocalDate.now().getYear();
        LocalDate navidad = LocalDate.of(anio, 12, 25);
        while (!navidad.isAfter(LocalDate.now())
                || navidad.getDayOfWeek() == DayOfWeek.SATURDAY
                || navidad.getDayOfWeek() == DayOfWeek.SUNDAY) {
            anio++;
            navidad = LocalDate.of(anio, 12, 25);
        }
        return navidad;
    }

    private static Vehiculo crearVehiculoEjemplo(Long vehiculoId, Long clienteId, String matricula) {
        Cliente cliente = new Cliente("Cliente " + clienteId, "60000000" + clienteId);
        cliente.setId(clienteId);
        Vehiculo vehiculo = new Vehiculo(matricula, "Seat", "Ibiza", 2021, cliente);
        vehiculo.setId(vehiculoId);
        return vehiculo;
    }

    private static CitaPrevia crearCitaActiva(Long id, LocalDate fecha, String franja, Long vehiculoId) {
        Vehiculo vehiculo = crearVehiculoEjemplo(vehiculoId, vehiculoId, "100" + vehiculoId + "ABC");
        CitaPrevia cita = new CitaPrevia(vehiculo.getCliente(), vehiculo, fecha, franja, "Mantenimiento", "", "CONFIRMADA");
        cita.setId(id);
        return cita;
    }

    // =========================================================================
    // 1. ANÁLISIS DE VALORES LÍMITE (AVL) — CN-01 a CN-16
    // =========================================================================
    @Nested
    @DisplayName("1. Análisis de Valores Límite (AVL)")
    class AnalisisValoresLimite {

        private final PasswordSecurityService passwordService = new PasswordSecurityService();

        @Test
        @DisplayName("CN-01 [AVL]: Contraseña con 7 caracteres (límite inferior - 1) es rechazada")
        void cn01_PasswordSieteCaracteresRechazada() {
            assertThrows(IllegalArgumentException.class,
                    () -> passwordService.validarFortaleza("Abc1234"));
        }

        @Test
        @DisplayName("CN-02 [AVL]: Contraseña con exactamente 8 caracteres alfanuméricos es aceptada")
        void cn02_PasswordOchoCaracteresAceptada() {
            assertDoesNotThrow(() -> passwordService.validarFortaleza("Abc12345"));
        }

        @Test
        @DisplayName("CN-03 [AVL]: Contraseña con 9 caracteres (límite inferior + 1) es aceptada")
        void cn03_PasswordNueveCaracteresAceptada() {
            assertDoesNotThrow(() -> passwordService.validarFortaleza("Abc123456"));
        }

        @Test
        @DisplayName("CN-04 [AVL]: Citas 1ª y 2ª en la misma franja horaria (límite máximo = 2) son aceptadas")
        void cn04_AforoFranjaUnoYDosAceptadas() {
            LocalDate lunes = proximoLunesLaborable();
            CitaPreviaRepository citaRepo = mock(CitaPreviaRepository.class);
            VehiculoRepository vehiculoRepo = mock(VehiculoRepository.class);
            CitaPreviaService service = new CitaPreviaService();
            ReflectionTestUtils.setField(service, "citaRepository", citaRepo);
            ReflectionTestUtils.setField(service, "vehiculoRepository", vehiculoRepo);

            Vehiculo v1 = crearVehiculoEjemplo(1L, 1L, "1111AAA");
            Vehiculo v2 = crearVehiculoEjemplo(2L, 2L, "2222BBB");
            when(vehiculoRepo.findById(1L)).thenReturn(Optional.of(v1));
            when(vehiculoRepo.findById(2L)).thenReturn(Optional.of(v2));
            when(citaRepo.findByCodigoCita(anyString())).thenReturn(Optional.empty());
            when(citaRepo.save(any(CitaPrevia.class))).thenAnswer(inv -> inv.getArgument(0));

            // 1ª cita en 09:00 (0 previas)
            when(citaRepo.findByFechaOrderByFranjaHorariaAsc(lunes)).thenReturn(List.of());
            Map<String, Object> primera = service.crearCita(
                    1L, 1L, null, null, null, null, null,
                    lunes, "09:00", "Revisión", "", "CONFIRMADA"
            );
            assertEquals("09:00", primera.get("franjaHoraria"));
            assertNotNull(primera.get("codigoCita"));

            // 2ª cita en 09:00 (1 previa)
            CitaPrevia previa = crearCitaActiva(10L, lunes, "09:00", 1L);
            when(citaRepo.findByFechaOrderByFranjaHorariaAsc(lunes)).thenReturn(List.of(previa));
            Map<String, Object> segunda = service.crearCita(
                    2L, 2L, null, null, null, null, null,
                    lunes, "09:00", "Cambio de aceite", "", "CONFIRMADA"
            );
            assertEquals("09:00", segunda.get("franjaHoraria"));
            assertNotNull(segunda.get("codigoCita"));
        }

        @Test
        @DisplayName("CN-05 [AVL]: 3ª cita en la misma franja horaria (límite + 1) es rechazada")
        void cn05_AforoFranjaTerceraRechazada() {
            LocalDate lunes = proximoLunesLaborable();
            CitaPreviaRepository citaRepo = mock(CitaPreviaRepository.class);
            VehiculoRepository vehiculoRepo = mock(VehiculoRepository.class);
            CitaPreviaService service = new CitaPreviaService();
            ReflectionTestUtils.setField(service, "citaRepository", citaRepo);
            ReflectionTestUtils.setField(service, "vehiculoRepository", vehiculoRepo);

            Vehiculo v3 = crearVehiculoEjemplo(3L, 3L, "3333CCC");
            when(vehiculoRepo.findById(3L)).thenReturn(Optional.of(v3));
            when(citaRepo.findByFechaOrderByFranjaHorariaAsc(lunes)).thenReturn(List.of(
                    crearCitaActiva(1L, lunes, "09:00", 1L),
                    crearCitaActiva(2L, lunes, "09:00", 2L)
            ));

            assertThrows(IllegalStateException.class, () -> service.crearCita(
                    3L, 3L, null, null, null, null, null,
                    lunes, "09:00", "Frenos", "", "CONFIRMADA"
            ));
        }

        @Test
        @DisplayName("CN-06 [AVL]: 8ª cita del día (límite diario exacto = 8) es aceptada")
        void cn06_AforoDiarioOctavaAceptada() {
            LocalDate lunes = proximoLunesLaborable();
            CitaPreviaRepository citaRepo = mock(CitaPreviaRepository.class);
            VehiculoRepository vehiculoRepo = mock(VehiculoRepository.class);
            CitaPreviaService service = new CitaPreviaService();
            ReflectionTestUtils.setField(service, "citaRepository", citaRepo);
            ReflectionTestUtils.setField(service, "vehiculoRepository", vehiculoRepo);

            Vehiculo v8 = crearVehiculoEjemplo(8L, 8L, "8888HHH");
            when(vehiculoRepo.findById(8L)).thenReturn(Optional.of(v8));
            when(citaRepo.findByCodigoCita(anyString())).thenReturn(Optional.empty());
            when(citaRepo.save(any(CitaPrevia.class))).thenAnswer(inv -> inv.getArgument(0));

            List<CitaPrevia> sietePrevias = List.of(
                    crearCitaActiva(1L, lunes, "09:00", 1L),
                    crearCitaActiva(2L, lunes, "09:00", 2L),
                    crearCitaActiva(3L, lunes, "10:00", 3L),
                    crearCitaActiva(4L, lunes, "10:00", 4L),
                    crearCitaActiva(5L, lunes, "11:00", 5L),
                    crearCitaActiva(6L, lunes, "11:00", 6L),
                    crearCitaActiva(7L, lunes, "12:00", 7L)
            );
            when(citaRepo.findByFechaOrderByFranjaHorariaAsc(lunes)).thenReturn(sietePrevias);

            Map<String, Object> octava = service.crearCita(
                    8L, 8L, null, null, null, null, null,
                    lunes, "13:00", "ITV pre-revisión", "", "CONFIRMADA"
            );
            assertEquals("13:00", octava.get("franjaHoraria"));
            assertNotNull(octava.get("codigoCita"));
        }

        @Test
        @DisplayName("CN-07 [AVL]: 9ª cita del día (límite diario + 1) es rechazada")
        void cn07_AforoDiarioNovenaRechazada() {
            LocalDate lunes = proximoLunesLaborable();
            CitaPreviaRepository citaRepo = mock(CitaPreviaRepository.class);
            VehiculoRepository vehiculoRepo = mock(VehiculoRepository.class);
            CitaPreviaService service = new CitaPreviaService();
            ReflectionTestUtils.setField(service, "citaRepository", citaRepo);
            ReflectionTestUtils.setField(service, "vehiculoRepository", vehiculoRepo);

            Vehiculo v9 = crearVehiculoEjemplo(9L, 9L, "9999JJJ");
            when(vehiculoRepo.findById(9L)).thenReturn(Optional.of(v9));

            List<CitaPrevia> ochoPrevias = List.of(
                    crearCitaActiva(1L, lunes, "09:00", 1L),
                    crearCitaActiva(2L, lunes, "09:00", 2L),
                    crearCitaActiva(3L, lunes, "10:00", 3L),
                    crearCitaActiva(4L, lunes, "10:00", 4L),
                    crearCitaActiva(5L, lunes, "11:00", 5L),
                    crearCitaActiva(6L, lunes, "11:00", 6L),
                    crearCitaActiva(7L, lunes, "12:00", 7L),
                    crearCitaActiva(8L, lunes, "12:00", 8L)
            );
            when(citaRepo.findByFechaOrderByFranjaHorariaAsc(lunes)).thenReturn(ochoPrevias);

            assertThrows(IllegalStateException.class, () -> service.crearCita(
                    9L, 9L, null, null, null, null, null,
                    lunes, "16:00", "Diagnosis", "", "CONFIRMADA"
            ));
        }

        @Test
        @DisplayName("CN-08 [AVL]: Actualizar stock a -1 (límite inferior - 1) es rechazado")
        void cn08_ActualizarStockNegativoRechazado() {
            MaterialRepository matRepo = mock(MaterialRepository.class);
            MaterialService service = new MaterialService();
            ReflectionTestUtils.setField(service, "materialRepository", matRepo);

            Material mat = new Material("Filtro aceite", "Bosch", 5, 18.0);
            mat.setId(1L);
            when(matRepo.findById(1L)).thenReturn(Optional.of(mat));

            assertThrows(IllegalArgumentException.class, () -> service.actualizarStock(1L, -1));
        }

        @Test
        @DisplayName("CN-09 [AVL]: Actualizar stock a 0 (límite inferior válido) es aceptado")
        void cn09_ActualizarStockCeroAceptado() {
            MaterialRepository matRepo = mock(MaterialRepository.class);
            MaterialService service = new MaterialService();
            ReflectionTestUtils.setField(service, "materialRepository", matRepo);

            Material mat = new Material("Filtro aceite", "Bosch", 5, 18.0);
            mat.setId(1L);
            when(matRepo.findById(1L)).thenReturn(Optional.of(mat));
            when(matRepo.save(any(Material.class))).thenAnswer(inv -> inv.getArgument(0));

            var resp = service.actualizarStock(1L, 0);
            assertEquals(0, resp.getStockDisponible());
        }

        @Test
        @DisplayName("CN-10 [AVL]: Consumir cantidad exactamente igual al stock disponible (5 de 5) deja stock 0")
        void cn10_ConsumoExactoIgualStockDisponible() {
            MaterialRepository matRepo = mock(MaterialRepository.class);
            ReparacionRepository repRepo = mock(ReparacionRepository.class);
            ReparacionMaterialRepository repMatRepo = mock(ReparacionMaterialRepository.class);
            ReparacionService repService = mock(ReparacionService.class);

            MaterialService service = new MaterialService();
            ReflectionTestUtils.setField(service, "materialRepository", matRepo);
            ReflectionTestUtils.setField(service, "reparacionRepository", repRepo);
            ReflectionTestUtils.setField(service, "reparacionMaterialRepository", repMatRepo);
            ReflectionTestUtils.setField(service, "reparacionService", repService);

            Reparacion rep = new Reparacion();
            rep.setId(10L);
            Material mat = new Material("Pastillas freno", "Delanteras", 5, 25.0);
            mat.setId(1L);
            ReparacionMaterial usoGuardado = new ReparacionMaterial(rep, mat, 5);

            when(repRepo.findById(10L)).thenReturn(Optional.of(rep));
            when(repService.tienePresupuestoAceptado(10L)).thenReturn(true);
            when(matRepo.findById(1L)).thenReturn(Optional.of(mat));
            when(repMatRepo.save(any(ReparacionMaterial.class))).thenAnswer(inv -> inv.getArgument(0));
            when(matRepo.save(any(Material.class))).thenAnswer(inv -> inv.getArgument(0));
            when(repMatRepo.findByReparacionId(10L)).thenReturn(List.of(usoGuardado));

            var resp = service.usarMaterialEnReparacion(10L, 1L, 5);
            assertEquals(0, resp.getStockDisponible());
        }

        @Test
        @DisplayName("CN-11 [AVL]: Consumir stock + 1 (6 de 5 disponibles) es rechazado")
        void cn11_ConsumoSuperiorAStockRechazado() {
            MaterialRepository matRepo = mock(MaterialRepository.class);
            ReparacionRepository repRepo = mock(ReparacionRepository.class);
            ReparacionService repService = mock(ReparacionService.class);

            MaterialService service = new MaterialService();
            ReflectionTestUtils.setField(service, "materialRepository", matRepo);
            ReflectionTestUtils.setField(service, "reparacionRepository", repRepo);
            ReflectionTestUtils.setField(service, "reparacionService", repService);

            Reparacion rep = new Reparacion();
            rep.setId(10L);
            Material mat = new Material("Pastillas freno", "Delanteras", 5, 25.0);
            mat.setId(1L);

            when(repRepo.findById(10L)).thenReturn(Optional.of(rep));
            when(repService.tienePresupuestoAceptado(10L)).thenReturn(true);
            when(matRepo.findById(1L)).thenReturn(Optional.of(mat));

            assertThrows(IllegalArgumentException.class,
                    () -> service.usarMaterialEnReparacion(10L, 1L, 6));
        }

        @Test
        @DisplayName("CN-12 [AVL]: Precio unitario de material: 0.00 rechazado, 0.01 aceptado")
        void cn12_PrecioUnitarioMaterialLimites() {
            MaterialRepository matRepo = mock(MaterialRepository.class);
            MaterialService service = new MaterialService();
            ReflectionTestUtils.setField(service, "materialRepository", matRepo);

            Material mat = new Material("Arandela", "Cobre", 20, 1.50);
            mat.setId(1L);
            when(matRepo.findById(1L)).thenReturn(Optional.of(mat));
            when(matRepo.save(any(Material.class))).thenAnswer(inv -> inv.getArgument(0));

            assertThrows(IllegalArgumentException.class,
                    () -> service.actualizarMaterial(1L, "Arandela", "Desc", 0.0));

            var resp = service.actualizarMaterial(1L, "Arandela", "Desc", 0.01);
            assertEquals(0.01, resp.getPrecioUnitario(), 0.0001);
        }

        @Test
        @DisplayName("CN-13 [AVL]: Margen de beneficio fuera de rango (-0.01 y 500.01) es rechazado")
        void cn13_MargenBeneficioFueraLimitesRechazado() {
            ConfiguracionTallerRepository repo = mock(ConfiguracionTallerRepository.class);
            ConfiguracionTallerService service = new ConfiguracionTallerService();
            ReflectionTestUtils.setField(service, "configuracionRepository", repo);
            when(repo.findAll()).thenReturn(List.of(new ConfiguracionTaller(15.0, 35.0, 2000.0)));

            assertThrows(IllegalArgumentException.class,
                    () -> service.actualizarConfiguracion(-0.01, null, null));
            assertThrows(IllegalArgumentException.class,
                    () -> service.actualizarConfiguracion(500.01, null, null));
        }

        @Test
        @DisplayName("CN-14 [AVL]: Margen de beneficio en límites exactos (0.0 y 500.0) es aceptado")
        void cn14_MargenBeneficioEnLimitesAceptado() {
            ConfiguracionTallerRepository repo = mock(ConfiguracionTallerRepository.class);
            ConfiguracionTallerService service = new ConfiguracionTallerService();
            ReflectionTestUtils.setField(service, "configuracionRepository", repo);
            when(repo.findAll()).thenReturn(List.of(new ConfiguracionTaller(15.0, 35.0, 2000.0)));
            when(repo.save(any(ConfiguracionTaller.class))).thenAnswer(inv -> inv.getArgument(0));

            ConfiguracionTaller cfgMin = service.actualizarConfiguracion(0.0, null, null);
            assertEquals(0.0, cfgMin.getMargenBeneficioPorcentaje(), 0.0001);

            ConfiguracionTaller cfgMax = service.actualizarConfiguracion(500.0, null, null);
            assertEquals(500.0, cfgMax.getMargenBeneficioPorcentaje(), 0.0001);
        }

        @Test
        @DisplayName("CN-15 [AVL]: Tarifa hora mano de obra (0.00 vs 0.01) y fondo inicial (-0.01 vs 0.00)")
        void cn15_ManoObraYFondoInicialLimites() {
            ConfiguracionTallerRepository repo = mock(ConfiguracionTallerRepository.class);
            ConfiguracionTallerService service = new ConfiguracionTallerService();
            ReflectionTestUtils.setField(service, "configuracionRepository", repo);
            when(repo.findAll()).thenReturn(List.of(new ConfiguracionTaller(15.0, 35.0, 2000.0)));
            when(repo.save(any(ConfiguracionTaller.class))).thenAnswer(inv -> inv.getArgument(0));

            assertThrows(IllegalArgumentException.class,
                    () -> service.actualizarConfiguracion(null, 0.0, null));
            ConfiguracionTaller cfgHora = service.actualizarConfiguracion(null, 0.01, null);
            assertEquals(0.01, cfgHora.getPrecioHoraManoObra(), 0.0001);

            assertThrows(IllegalArgumentException.class,
                    () -> service.actualizarConfiguracion(null, null, -0.01));
            ConfiguracionTaller cfgFondo = service.actualizarConfiguracion(null, null, 0.0);
            assertEquals(0.0, cfgFondo.getFondoInicial(), 0.0001);
        }

        @Test
        @DisplayName("CN-16 [AVL]: Año de vehículo: 1899 y añoActual+1 rechazados; 1900 y añoActual aceptados")
        void cn16_AnioVehiculoLimites() {
            VehiculoRepository vehiculoRepo = mock(VehiculoRepository.class);
            VehiculoService service = new VehiculoService();
            ReflectionTestUtils.setField(service, "vehiculoRepository", vehiculoRepo);

            Vehiculo vehiculo = crearVehiculoEjemplo(1L, 1L, "1234XYZ");
            when(vehiculoRepo.findById(1L)).thenReturn(Optional.of(vehiculo));
            when(vehiculoRepo.findByMatricula("1234XYZ")).thenReturn(Optional.of(vehiculo));
            when(vehiculoRepo.save(any(Vehiculo.class))).thenAnswer(inv -> inv.getArgument(0));

            int anioActual = LocalDate.now().getYear();

            assertThrows(IllegalArgumentException.class,
                    () -> service.actualizarVehiculo(1L, "1234XYZ", "Ford", "Focus", 1899));
            assertThrows(IllegalArgumentException.class,
                    () -> service.actualizarVehiculo(1L, "1234XYZ", "Ford", "Focus", anioActual + 1));

            var respMin = service.actualizarVehiculo(1L, "1234XYZ", "Ford", "Focus", 1900);
            assertEquals(1900, respMin.getAno());

            var respMax = service.actualizarVehiculo(1L, "1234XYZ", "Ford", "Focus", anioActual);
            assertEquals(anioActual, respMax.getAno());
        }
    }

    // =========================================================================
    // 2. PARTICIÓN DE EQUIVALENCIA (PE) — CN-17 a CN-22
    // =========================================================================
    @Nested
    @DisplayName("2. Partición de Equivalencia (PE)")
    class ParticionEquivalencia {

        @Test
        @DisplayName("CN-17 [PE]: Contraseñas inválidas (nula, espacios, solo letras, solo números) son rechazadas")
        void cn17_ParticionesInvalidasPassword() {
            PasswordSecurityService passwordService = new PasswordSecurityService();

            assertThrows(IllegalArgumentException.class, () -> passwordService.validarFortaleza(null));
            assertThrows(IllegalArgumentException.class, () -> passwordService.validarFortaleza("   "));
            assertThrows(IllegalArgumentException.class, () -> passwordService.validarFortaleza("abcdefgh"));
            assertThrows(IllegalArgumentException.class, () -> passwordService.validarFortaleza("12345678"));
        }

        @Test
        @DisplayName("CN-18 [PE]: Cita previa rechaza franjas horarias fuera de catálogo (08:00, 14:00, null)")
        void cn18_FranjasHorariasInvalidas() {
            LocalDate lunes = proximoLunesLaborable();
            CitaPreviaService service = new CitaPreviaService();

            assertThrows(IllegalArgumentException.class, () -> service.crearCita(
                    1L, 1L, null, null, null, null, null,
                    lunes, "08:00", "Revisión", "", "CONFIRMADA"
            ));
            assertThrows(IllegalArgumentException.class, () -> service.crearCita(
                    1L, 1L, null, null, null, null, null,
                    lunes, "14:00", "Revisión", "", "CONFIRMADA"
            ));
            assertThrows(IllegalArgumentException.class, () -> service.crearCita(
                    1L, 1L, null, null, null, null, null,
                    lunes, null, "Revisión", "", "CONFIRMADA"
            ));
        }

        @Test
        @DisplayName("CN-19 [PE]: Cita previa rechaza fecha pasada y día festivo nacional")
        void cn19_FechasInvalidasPasadaYFestivo() {
            CitaPreviaService service = new CitaPreviaService();
            LocalDate ayer = LocalDate.now().minusDays(1);
            LocalDate navidad = proximoFestivoNavidad();

            assertThrows(IllegalArgumentException.class, () -> service.crearCita(
                    1L, 1L, null, null, null, null, null,
                    ayer, "10:00", "Revisión", "", "CONFIRMADA"
            ));
            assertThrows(IllegalArgumentException.class, () -> service.crearCita(
                    1L, 1L, null, null, null, null, null,
                    navidad, "10:00", "Revisión", "", "CONFIRMADA"
            ));
        }

        @Test
        @DisplayName("CN-20 [PE]: Solicitud pública de cita valida particiones de email y fuerza estado PENDIENTE")
        void cn20_EmailEnSolicitudPublicaCitas() {
            LocalDate lunes = proximoLunesLaborable();
            CitaPreviaRepository citaRepo = mock(CitaPreviaRepository.class);
            ClienteRepository clienteRepo = mock(ClienteRepository.class);
            VehiculoRepository vehiculoRepo = mock(VehiculoRepository.class);

            CitaPreviaService service = new CitaPreviaService();
            ReflectionTestUtils.setField(service, "citaRepository", citaRepo);
            ReflectionTestUtils.setField(service, "clienteRepository", clienteRepo);
            ReflectionTestUtils.setField(service, "vehiculoRepository", vehiculoRepo);

            when(vehiculoRepo.findByMatricula("4444DDD")).thenReturn(Optional.empty());
            when(clienteRepo.findByTelefono("611222333")).thenReturn(Optional.empty());
            when(clienteRepo.save(any(Cliente.class))).thenAnswer(inv -> {
                Cliente c = inv.getArgument(0);
                c.setId(20L);
                return c;
            });
            when(vehiculoRepo.save(any(Vehiculo.class))).thenAnswer(inv -> {
                Vehiculo v = inv.getArgument(0);
                v.setId(30L);
                return v;
            });
            when(citaRepo.findByFechaOrderByFranjaHorariaAsc(lunes)).thenReturn(List.of());
            when(citaRepo.findByCodigoCita(anyString())).thenReturn(Optional.empty());
            when(citaRepo.save(any(CitaPrevia.class))).thenAnswer(inv -> inv.getArgument(0));

            for (String emailInvalido : List.of("sin-arroba", "a@b", "a b@c.com")) {
                assertThrows(IllegalArgumentException.class, () -> service.crearCita(
                        null, null, "4444DDD", "Carlos Ruiz", "611222333",
                        emailInvalido, "Toyota", "Corolla", 2022,
                        lunes, "10:00", "Mantenimiento", "", "CONFIRMADA", true
                ));
            }

            Map<String, Object> citaPublica = service.crearCita(
                    null, null, "4444DDD", "Carlos Ruiz", "611222333",
                    "cliente@motorflow.es", "Toyota", "Corolla", 2022,
                    lunes, "10:00", "Mantenimiento", "", "CONFIRMADA", true
            );
            assertEquals("PENDIENTE", citaPublica.get("estado"));
            assertEquals("cliente@motorflow.es", citaPublica.get("emailContacto"));
        }

        @Test
        @DisplayName("CN-21 [PE]: Subida de foto en incidencia rechaza PDF/TXT y acepta PNG válido")
        void cn21_TipoArchivoIncidencia() {
            ReparacionRepository repRepo = mock(ReparacionRepository.class);
            IncidenciaReparacionRepository incRepo = mock(IncidenciaReparacionRepository.class);
            ReparacionService service = new ReparacionService();
            ReflectionTestUtils.setField(service, "reparacionRepository", repRepo);
            ReflectionTestUtils.setField(service, "incidenciaRepository", incRepo);

            Reparacion rep = new Reparacion();
            rep.setId(1L);
            rep.setEstado(EstadoReparacion.EN_PROCESO);
            when(repRepo.findById(1L)).thenReturn(Optional.of(rep));
            when(incRepo.save(any(IncidenciaReparacion.class))).thenAnswer(inv -> {
                IncidenciaReparacion inc = inv.getArgument(0);
                if (inc.getId() == null) {
                    inc.setId(10L);
                }
                return inc;
            });

            MockMultipartFile pdf = new MockMultipartFile("foto", "doc.pdf", "application/pdf", new byte[]{1, 2, 3});
            MockMultipartFile txt = new MockMultipartFile("foto", "notas.txt", "text/plain", new byte[]{1, 2, 3});
            MockMultipartFile png = new MockMultipartFile("foto", "averia.png", "image/png", new byte[]{1, 2, 3, 4});

            assertThrows(IllegalArgumentException.class,
                    () -> service.registrarIncidencia(1L, "Adjunto PDF", 0.0, pdf));
            assertThrows(IllegalArgumentException.class,
                    () -> service.registrarIncidencia(1L, "Adjunto TXT", 0.0, txt));

            Map<String, Object> res = service.registrarIncidencia(1L, "Grieta en correa", 30.0, png);
            assertEquals("/api/reparaciones/1/incidencias/10/foto", res.get("rutaFoto"));
        }

        @Test
        @DisplayName("CN-22 [PE]: Calendario de apertura rechaza entradas inválidas y normaliza tildes e ISO")
        void cn22_CalendarioAperturaParticiones() {
            ConfiguracionTallerRepository repo = mock(ConfiguracionTallerRepository.class);
            ConfiguracionTallerService service = new ConfiguracionTallerService();
            ReflectionTestUtils.setField(service, "configuracionRepository", repo);
            when(repo.findAll()).thenReturn(List.of(new ConfiguracionTaller(15.0, 35.0, 2000.0)));
            when(repo.save(any(ConfiguracionTaller.class))).thenAnswer(inv -> inv.getArgument(0));

            assertThrows(IllegalArgumentException.class, () -> service.actualizarConfiguracionCompleta(
                    null, null, null, List.of("FUNDINGO"), null, null));
            assertThrows(IllegalArgumentException.class, () -> service.actualizarConfiguracionCompleta(
                    null, null, null, List.of(), null, null));
            assertThrows(IllegalArgumentException.class, () -> service.actualizarConfiguracionCompleta(
                    null, null, null, null, List.of("15/08/2026"), null));

            ConfiguracionTaller ok = service.actualizarConfiguracionCompleta(
                    null, null, null, List.of("MIÉRCOLES", "SÁBADO"), List.of("2026-08-15"), null);
            assertEquals("MIERCOLES,SABADO", ok.getDiasApertura());
            assertEquals("2026-08-15", ok.getDiasCerradosEspeciales());
        }
    }

    // =========================================================================
    // 3. TABLA DE DECISIÓN RBAC SOBRE API REST (MOCKMVC) — CN-23 a CN-28
    // =========================================================================
    @Nested
    @DisplayName("3. Tabla de Decisión RBAC sobre API REST (MockMvc)")
    class TablaDecisionRbacApi {

        private MockMvc mockMvc;
        private TokenSessionService tokenSessionService;
        private ConfiguracionTallerService configuracionService;

        private String tokenAdmin;
        private String tokenRecepcionista;
        private String tokenMecanico;
        private String tokenCliente;

        @BeforeEach
        void setUp() {
            tokenSessionService = new TokenSessionService();
            AuthSecurityInterceptor authInterceptor = new AuthSecurityInterceptor();
            ReflectionTestUtils.setField(authInterceptor, "tokenSessionService", tokenSessionService);

            configuracionService = mock(ConfiguracionTallerService.class);
            ConfiguracionTallerController controller = new ConfiguracionTallerController();
            ReflectionTestUtils.setField(controller, "configuracionService", configuracionService);

            mockMvc = MockMvcBuilders.standaloneSetup(controller)
                    .addInterceptors(authInterceptor)
                    .build();

            ConfiguracionTaller cfgBase = new ConfiguracionTaller(15.0, 35.0, 2000.0);
            cfgBase.setId(1L);
            when(configuracionService.obtenerConfiguracion()).thenReturn(cfgBase);

            ConfiguracionTaller cfgActualizada = new ConfiguracionTaller(18.0, 40.0, 2000.0);
            cfgActualizada.setId(1L);
            when(configuracionService.actualizarConfiguracionCompleta(
                    any(), any(), any(), any(), any(), any()
            )).thenReturn(cfgActualizada);

            tokenAdmin = tokenSessionService.crearSesion(1L, "admin@taller.com", "ADMIN");
            tokenRecepcionista = tokenSessionService.crearSesion(2L, "laura@taller.com", "RECEPCIONISTA");
            tokenMecanico = tokenSessionService.crearSesion(3L, "pedro@taller.com", "MECANICO");
            tokenCliente = tokenSessionService.crearSesion(4L, "juan@email.com", "CLIENTE");
        }

        @Test
        @DisplayName("CN-23 [RBAC]: PUT /api/configuracion sin cabecera Authorization devuelve HTTP 401")
        void cn23_PutConfiguracionSinTokenDevuelve401() throws Exception {
            mockMvc.perform(put("/api/configuracion")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"margenBeneficioPorcentaje\":18.0}"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("CN-24 [RBAC]: PUT /api/configuracion con token inválido devuelve HTTP 401")
        void cn24_PutConfiguracionTokenInvalidoDevuelve401() throws Exception {
            mockMvc.perform(put("/api/configuracion")
                            .header("Authorization", "Bearer token-invalido")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"margenBeneficioPorcentaje\":18.0}"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("CN-25 [RBAC]: PUT /api/configuracion con CLIENTE, MECANICO y RECEPCIONISTA devuelve HTTP 403")
        void cn25_PutConfiguracionRolesSinPermisoDevuelve403() throws Exception {
            for (String token : List.of(tokenCliente, tokenMecanico, tokenRecepcionista)) {
                mockMvc.perform(put("/api/configuracion")
                                .header("Authorization", "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"margenBeneficioPorcentaje\":18.0}"))
                        .andExpect(status().isForbidden());
            }
        }

        @Test
        @DisplayName("CN-26 [RBAC]: PUT /api/configuracion con rol ADMIN y JSON válido devuelve HTTP 200")
        void cn26_PutConfiguracionAdminDevuelve200() throws Exception {
            mockMvc.perform(put("/api/configuracion")
                            .header("Authorization", "Bearer " + tokenAdmin)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"margenBeneficioPorcentaje\":18.0,\"precioHoraManoObra\":40.0}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.margenBeneficioPorcentaje").value(18.0))
                    .andExpect(jsonPath("$.precioHoraManoObra").value(40.0))
                    .andExpect(jsonPath("$.mensaje").exists());
        }

        @Test
        @DisplayName("CN-27 [RBAC]: PUT /api/configuracion con valor no numérico devuelve HTTP 400 y campo error")
        void cn27_PutConfiguracionValorNoNumericoDevuelve400() throws Exception {
            mockMvc.perform(put("/api/configuracion")
                            .header("Authorization", "Bearer " + tokenAdmin)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"margenBeneficioPorcentaje\":\"no-es-numero\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").exists());
        }

        @Test
        @DisplayName("CN-28 [RBAC]: GET /api/configuracion permite ADMIN, RECEPCIONISTA y MECANICO (200) y bloquea CLIENTE (403)")
        void cn28_GetConfiguracionMatrizPermisos() throws Exception {
            for (String tokenPermitido : List.of(tokenAdmin, tokenRecepcionista, tokenMecanico)) {
                mockMvc.perform(get("/api/configuracion")
                                .header("Authorization", "Bearer " + tokenPermitido))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.precioHoraManoObra").value(35.0));
            }

            mockMvc.perform(get("/api/configuracion")
                            .header("Authorization", "Bearer " + tokenCliente))
                    .andExpect(status().isForbidden());
        }
    }

    // =========================================================================
    // 4. TRANSICIÓN DE ESTADOS DE REPARACIÓN — CN-29 a CN-31
    // =========================================================================
    @Nested
    @DisplayName("4. Transición de Estados de Reparación")
    class TransicionEstadosReparacion {

        private Reparacion crearReparacionConMecanico(Long repId, EstadoReparacion estado) {
            Vehiculo vehiculo = crearVehiculoEjemplo(1L, 1L, "5555EEE");
            Usuario recepcionista = new Usuario("Laura", "laura@taller.com", "hash", "600000010", Rol.RECEPCIONISTA);
            recepcionista.setId(2L);
            Usuario mecanico = new Usuario("Pedro", "pedro@taller.com", "hash", "600000011", Rol.MECANICO);
            mecanico.setId(3L);

            Reparacion rep = new Reparacion(vehiculo, recepcionista, "Cambio embrague", 450.0, 2);
            rep.setId(repId);
            rep.setMecanico(mecanico);
            rep.setEstado(estado);
            return rep;
        }

        private ReparacionService crearReparacionService(Reparacion rep, boolean conFactura) {
            ReparacionRepository repRepo = mock(ReparacionRepository.class);
            PresupuestoReparacionRepository presRepo = mock(PresupuestoReparacionRepository.class);
            FacturaRepository facRepo = mock(FacturaRepository.class);
            ReparacionMaterialRepository repMatRepo = mock(ReparacionMaterialRepository.class);
            IncidenciaReparacionRepository incRepo = mock(IncidenciaReparacionRepository.class);
            ConfiguracionTallerService cfgService = mock(ConfiguracionTallerService.class);

            when(repRepo.findById(rep.getId())).thenReturn(Optional.of(rep));
            when(repRepo.save(any(Reparacion.class))).thenAnswer(inv -> inv.getArgument(0));
            when(repMatRepo.findByReparacionId(rep.getId())).thenReturn(new ArrayList<>());
            when(incRepo.findByReparacionIdOrderByFechaAsc(rep.getId())).thenReturn(List.of());
            when(cfgService.obtenerConfiguracion()).thenReturn(new ConfiguracionTaller(15.0, 35.0, 2000.0));

            PresupuestoReparacion presupuesto = new PresupuestoReparacion(
                    "PRES-001", rep, "Embrague desgastado", LocalDate.now().plusDays(15), 15.0, 21.0);
            presupuesto.setId(1L);
            presupuesto.setEstado("ACEPTADO");
            when(presRepo.findByReparacionId(rep.getId())).thenReturn(Optional.of(presupuesto));

            if (conFactura) {
                Factura factura = new Factura("FAC-001", rep, 100.0, 2.0, 35.0, 15.0, 21.0);
                factura.setId(1L);
                when(facRepo.findByReparacionId(rep.getId())).thenReturn(Optional.of(factura));
            } else {
                when(facRepo.findByReparacionId(rep.getId())).thenReturn(Optional.empty());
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

        @Test
        @DisplayName("CN-29 [Estados]: Flujo válido PENDIENTE->EN_PROCESO->FINALIZADA->CONFIRMADA->ENTREGADA y PENDIENTE->CANCELADA")
        void cn29_TransicionesValidasFlujoCompleto() {
            Reparacion rep = crearReparacionConMecanico(1L, EstadoReparacion.PENDIENTE);
            ReparacionService service = crearReparacionService(rep, true);

            assertEquals("EN_PROCESO", service.actualizarEstado(1L, "EN_PROCESO").getEstado());
            assertEquals("FINALIZADA", service.actualizarEstado(1L, "FINALIZADA").getEstado());
            assertEquals("CONFIRMADA", service.actualizarEstado(1L, "CONFIRMADA").getEstado());
            assertEquals("ENTREGADA", service.actualizarEstado(1L, "ENTREGADA").getEstado());

            Reparacion repCancelable = crearReparacionConMecanico(2L, EstadoReparacion.PENDIENTE);
            ReparacionService serviceCancel = crearReparacionService(repCancelable, false);
            assertEquals("CANCELADA", serviceCancel.actualizarEstado(2L, "CANCELADA").getEstado());
        }

        @Test
        @DisplayName("CN-30 [Estados]: Saltos ilegales y retrocesos bloqueados en el ciclo de vida son rechazados")
        void cn30_TransicionesIlegalesYRetrocesosRechazados() {
            Reparacion repPendiente = crearReparacionConMecanico(1L, EstadoReparacion.PENDIENTE);
            ReparacionService sPend = crearReparacionService(repPendiente, false);
            assertThrows(IllegalArgumentException.class, () -> sPend.actualizarEstado(1L, "FINALIZADA"));
            assertThrows(IllegalArgumentException.class, () -> sPend.actualizarEstado(1L, "CONFIRMADA"));
            assertThrows(IllegalArgumentException.class, () -> sPend.actualizarEstado(1L, "ENTREGADA"));

            Reparacion repEnProceso = crearReparacionConMecanico(2L, EstadoReparacion.EN_PROCESO);
            ReparacionService sProc = crearReparacionService(repEnProceso, false);
            assertThrows(IllegalArgumentException.class, () -> sProc.actualizarEstado(2L, "CONFIRMADA"));
            assertThrows(IllegalArgumentException.class, () -> sProc.actualizarEstado(2L, "ENTREGADA"));

            Reparacion repFinalizada = crearReparacionConMecanico(3L, EstadoReparacion.FINALIZADA);
            ReparacionService sFin = crearReparacionService(repFinalizada, false);
            assertThrows(IllegalArgumentException.class, () -> sFin.actualizarEstado(3L, "ENTREGADA"));
            assertThrows(IllegalArgumentException.class, () -> sFin.actualizarEstado(3L, "CANCELADA"));
            assertThrows(IllegalArgumentException.class, () -> sFin.actualizarEstado(3L, "EN_PROCESO"));

            Reparacion repEntregada = crearReparacionConMecanico(4L, EstadoReparacion.ENTREGADA);
            ReparacionService sEnt = crearReparacionService(repEntregada, true);
            assertThrows(IllegalArgumentException.class, () -> sEnt.actualizarEstado(4L, "PENDIENTE"));

            Reparacion repCancelada = crearReparacionConMecanico(5L, EstadoReparacion.CANCELADA);
            ReparacionService sCanc = crearReparacionService(repCancelada, false);
            assertThrows(IllegalArgumentException.class, () -> sCanc.actualizarEstado(5L, "EN_PROCESO"));
        }

        @Test
        @DisplayName("CN-31 [Estados]: Estado inexistente ('DESCONOCIDO') es rechazado")
        void cn31_EstadoDesconocidoRechazado() {
            Reparacion rep = crearReparacionConMecanico(1L, EstadoReparacion.PENDIENTE);
            ReparacionService service = crearReparacionService(rep, false);

            assertThrows(IllegalArgumentException.class, () -> service.actualizarEstado(1L, "DESCONOCIDO"));
        }
    }

    // =========================================================================
    // 5. VERIFICACIÓN FUNCIONAL DE FACTURACIÓN — CN-32
    // =========================================================================
    @Nested
    @DisplayName("5. Verificación Funcional de Facturación")
    class VerificacionFuncionalFacturacion {

        @Test
        @DisplayName("CN-32 [Funcional]: Cálculo entrada-salida de Factura en caso límite cero y caso estándar")
        void cn32_CalculoFacturaLimitesYEstándar() {
            Factura facturaCero = new Factura();
            facturaCero.recalcularImportes(0.0, 0.0, 35.0, 15.0, 21.0);
            assertEquals(0.0, facturaCero.getSubtotalBase(), 0.0001);
            assertEquals(0.0, facturaCero.getBaseImponible(), 0.0001);
            assertEquals(0.0, facturaCero.getImporteIva(), 0.0001);
            assertEquals(0.0, facturaCero.getTotalFactura(), 0.0001);

            Factura facturaEstandar = new Factura();
            facturaEstandar.recalcularImportes(100.0, 2.0, 35.0, 15.0, 21.0);
            assertEquals(70.0, facturaEstandar.getSubtotalManoObra(), 0.0001);
            assertEquals(170.0, facturaEstandar.getSubtotalBase(), 0.0001);
            assertEquals(25.5, facturaEstandar.getImporteMargen(), 0.0001);
            assertEquals(195.5, facturaEstandar.getBaseImponible(), 0.0001);
            assertEquals(41.06, facturaEstandar.getImporteIva(), 0.0001);
            assertEquals(236.56, facturaEstandar.getTotalFactura(), 0.0001);
        }
    }
}
