package com.taller.controllers;

import com.taller.models.ConfiguracionTaller;
import com.taller.security.RequiereRol;
import com.taller.services.ConfiguracionTallerService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Controlador REST para consultar y actualizar la configuración económica y de apertura del taller
 * (porcentaje de margen de beneficio, precio por hora de mano de obra, fondo inicial y calendario de apertura).
 */
@RestController
@RequestMapping("/api/configuracion")
@CrossOrigin(originPatterns = "*")
public class ConfiguracionTallerController {

    @Autowired
    private ConfiguracionTallerService configuracionService;

    @RequiereRol({"ADMIN", "RECEPCIONISTA", "MECANICO"})
    @GetMapping
    public ResponseEntity<ConfiguracionTaller> obtenerConfiguracion() {
        return ResponseEntity.ok(configuracionService.obtenerConfiguracion());
    }

    @RequiereRol({"ADMIN"})
    @PutMapping
    public ResponseEntity<?> actualizarConfiguracion(@RequestBody Map<String, Object> body) {
        try {
            Double margen = body.get("margenBeneficioPorcentaje") != null
                    ? Double.valueOf(body.get("margenBeneficioPorcentaje").toString())
                    : null;
            Double precioHora = body.get("precioHoraManoObra") != null
                    ? Double.valueOf(body.get("precioHoraManoObra").toString())
                    : null;
            Double fondoInicial = body.get("fondoInicial") != null
                    ? Double.valueOf(body.get("fondoInicial").toString())
                    : null;

            List<String> diasApertura = extraerListaStrings(body, "diasApertura");
            List<String> diasCerradosEspeciales = extraerListaStrings(body, "diasCerradosEspeciales");
            Boolean cerrarFestivosNacionales = body.containsKey("cerrarFestivosNacionales") && body.get("cerrarFestivosNacionales") != null
                    ? Boolean.valueOf(body.get("cerrarFestivosNacionales").toString())
                    : null;

            ConfiguracionTaller actualizada = configuracionService.actualizarConfiguracionCompleta(
                    margen, precioHora, fondoInicial,
                    diasApertura, diasCerradosEspeciales, cerrarFestivosNacionales
            );

            Map<String, Object> respuesta = new LinkedHashMap<>();
            respuesta.put("id", actualizada.getId());
            respuesta.put("margenBeneficioPorcentaje", actualizada.getMargenBeneficioPorcentaje());
            respuesta.put("precioHoraManoObra", actualizada.getPrecioHoraManoObra());
            respuesta.put("fondoInicial", actualizada.getFondoInicial());
            respuesta.put("diasApertura", actualizada.getDiasApertura());
            respuesta.put("diasCerradosEspeciales", actualizada.getDiasCerradosEspeciales());
            respuesta.put("cerrarFestivosNacionales", actualizada.getCerrarFestivosNacionales());
            respuesta.put("mensaje", "Configuración del taller actualizada correctamente.");
            return ResponseEntity.ok(respuesta);
        } catch (NumberFormatException e) {
            return ResponseEntity.badRequest().body(Map.of("error", "Los valores numéricos de configuración no son válidos."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    private List<String> extraerListaStrings(Map<String, Object> body, String clave) {
        if (!body.containsKey(clave) || body.get(clave) == null) {
            return null;
        }
        Object valor = body.get(clave);
        if (valor instanceof Collection<?> col) {
            List<String> lista = new ArrayList<>();
            for (Object item : col) {
                if (item != null && !item.toString().isBlank()) {
                    lista.add(item.toString().trim());
                }
            }
            return lista;
        }
        String texto = valor.toString().trim();
        if (texto.isEmpty()) {
            return List.of();
        }
        return Arrays.stream(texto.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }
}
