package com.taller.services;

import com.taller.models.ConfiguracionTaller;
import com.taller.repositories.ConfiguracionTallerRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Servicio Singleton para gestionar los parámetros globales de configuración del taller:
 * - Porcentaje de margen de beneficio (%)
 * - Precio por hora de mano de obra (€/h)
 * - Fondo inicial de tesorería (€)
 * - Días de apertura semanal, cierre en festivos nacionales y fechas de cierre puntual
 */
@Service
public class ConfiguracionTallerService {

    private static final List<String> DIAS_SEMANA_ORDEN = List.of(
            "LUNES", "MARTES", "MIERCOLES", "JUEVES", "VIERNES", "SABADO", "DOMINGO"
    );

    private static final Map<String, DayOfWeek> MAPA_DIAS = Map.of(
            "LUNES", DayOfWeek.MONDAY,
            "MARTES", DayOfWeek.TUESDAY,
            "MIERCOLES", DayOfWeek.WEDNESDAY,
            "JUEVES", DayOfWeek.THURSDAY,
            "VIERNES", DayOfWeek.FRIDAY,
            "SABADO", DayOfWeek.SATURDAY,
            "DOMINGO", DayOfWeek.SUNDAY
    );

    @Autowired
    private ConfiguracionTallerRepository configuracionRepository;

    /**
     * Devuelve siempre la configuración activa del taller.
     * Si no existe todavía en la base de datos, crea el registro por defecto (15%, 35 €/h, 2000 €).
     */
    public synchronized ConfiguracionTaller obtenerConfiguracion() {
        List<ConfiguracionTaller> lista = configuracionRepository.findAll();
        if (lista.isEmpty()) {
            ConfiguracionTaller inicial = new ConfiguracionTaller(15.0, 35.0, 2000.0);
            return configuracionRepository.save(inicial);
        }
        return lista.get(0);
    }

    /**
     * Actualiza los parámetros de configuración del taller.
     * Las nuevas tarifas se aplican únicamente a reparaciones abiertas sin factura cerrada,
     * nuevos presupuestos y futuras facturas, preservando inmutables las facturas ya emitidas.
     */
    public synchronized ConfiguracionTaller actualizarConfiguracion(Double margenBeneficioPorcentaje,
                                                                     Double precioHoraManoObra,
                                                                     Double fondoInicial) {
        ConfiguracionTaller config = obtenerConfiguracion();

        if (margenBeneficioPorcentaje != null) {
            if (margenBeneficioPorcentaje < 0 || margenBeneficioPorcentaje > 500) {
                throw new IllegalArgumentException("El porcentaje de margen de beneficio debe estar entre 0% y 500%.");
            }
            config.setMargenBeneficioPorcentaje(Math.round(margenBeneficioPorcentaje * 100.0) / 100.0);
        }

        if (precioHoraManoObra != null) {
            if (precioHoraManoObra <= 0) {
                throw new IllegalArgumentException("El precio por hora de mano de obra debe ser mayor que 0 €.");
            }
            config.setPrecioHoraManoObra(Math.round(precioHoraManoObra * 100.0) / 100.0);
        }

        if (fondoInicial != null) {
            if (fondoInicial < 0) {
                throw new IllegalArgumentException("El fondo inicial no puede ser negativo.");
            }
            config.setFondoInicial(Math.round(fondoInicial * 100.0) / 100.0);
        }

        return configuracionRepository.save(config);
    }

    /**
     * Actualiza tanto los parámetros económicos como el calendario de apertura y cierres del taller.
     */
    public synchronized ConfiguracionTaller actualizarConfiguracionCompleta(Double margenBeneficioPorcentaje,
                                                                             Double precioHoraManoObra,
                                                                             Double fondoInicial,
                                                                             List<String> diasApertura,
                                                                             List<String> diasCerradosEspeciales,
                                                                             Boolean cerrarFestivosNacionales) {
        ConfiguracionTaller config = obtenerConfiguracion();

        if (margenBeneficioPorcentaje != null) {
            if (margenBeneficioPorcentaje < 0 || margenBeneficioPorcentaje > 500) {
                throw new IllegalArgumentException("El porcentaje de margen de beneficio debe estar entre 0% y 500%.");
            }
            config.setMargenBeneficioPorcentaje(Math.round(margenBeneficioPorcentaje * 100.0) / 100.0);
        }

        if (precioHoraManoObra != null) {
            if (precioHoraManoObra <= 0) {
                throw new IllegalArgumentException("El precio por hora de mano de obra debe ser mayor que 0 €.");
            }
            config.setPrecioHoraManoObra(Math.round(precioHoraManoObra * 100.0) / 100.0);
        }

        if (fondoInicial != null) {
            if (fondoInicial < 0) {
                throw new IllegalArgumentException("El fondo inicial no puede ser negativo.");
            }
            config.setFondoInicial(Math.round(fondoInicial * 100.0) / 100.0);
        }

        if (diasApertura != null) {
            Set<String> normalizados = new HashSet<>();
            for (String dia : diasApertura) {
                if (dia == null || dia.isBlank()) continue;
                String clave = dia.trim().toUpperCase()
                        .replace("Á", "A")
                        .replace("É", "E")
                        .replace("Í", "I")
                        .replace("Ó", "O")
                        .replace("Ú", "U");
                if (!MAPA_DIAS.containsKey(clave)) {
                    throw new IllegalArgumentException("Día de la semana no válido: " + dia);
                }
                normalizados.add(clave);
            }
            if (normalizados.isEmpty()) {
                throw new IllegalArgumentException("Debes seleccionar al menos un día de apertura semanal.");
            }
            String ordenado = DIAS_SEMANA_ORDEN.stream()
                    .filter(normalizados::contains)
                    .collect(Collectors.joining(","));
            config.setDiasApertura(ordenado);
        }

        if (diasCerradosEspeciales != null) {
            Set<LocalDate> fechasOrdenadas = new TreeSet<>();
            for (String fechaStr : diasCerradosEspeciales) {
                if (fechaStr == null || fechaStr.isBlank()) continue;
                try {
                    fechasOrdenadas.add(LocalDate.parse(fechaStr.trim()));
                } catch (DateTimeParseException e) {
                    throw new IllegalArgumentException("Formato de fecha de cierre no válido (use YYYY-MM-DD): " + fechaStr);
                }
            }
            String serializado = fechasOrdenadas.stream()
                    .map(LocalDate::toString)
                    .collect(Collectors.joining(","));
            config.setDiasCerradosEspeciales(serializado);
        }

        if (cerrarFestivosNacionales != null) {
            config.setCerrarFestivosNacionales(cerrarFestivosNacionales);
        }

        return configuracionRepository.save(config);
    }

    public Set<DayOfWeek> obtenerDiasApertura() {
        ConfiguracionTaller config = obtenerConfiguracion();
        Set<DayOfWeek> dias = EnumSet.noneOf(DayOfWeek.class);
        for (String token : config.getDiasApertura().split(",")) {
            DayOfWeek dow = MAPA_DIAS.get(token.trim().toUpperCase());
            if (dow != null) {
                dias.add(dow);
            }
        }
        if (dias.isEmpty()) {
            return EnumSet.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY);
        }
        return dias;
    }

    public Set<LocalDate> obtenerDiasCerradosEspeciales() {
        ConfiguracionTaller config = obtenerConfiguracion();
        String raw = config.getDiasCerradosEspeciales();
        if (raw == null || raw.isBlank()) {
            return Collections.emptySet();
        }
        Set<LocalDate> fechas = new HashSet<>();
        for (String token : raw.split(",")) {
            if (!token.isBlank()) {
                try {
                    fechas.add(LocalDate.parse(token.trim()));
                } catch (DateTimeParseException ignored) {
                }
            }
        }
        return fechas;
    }

    public boolean isCerrarFestivosNacionales() {
        return Boolean.TRUE.equals(obtenerConfiguracion().getCerrarFestivosNacionales());
    }
}
