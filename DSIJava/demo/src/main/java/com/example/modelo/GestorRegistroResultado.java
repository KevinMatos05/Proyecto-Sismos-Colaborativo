package com.example.modelo;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;
import java.util.Locale;

public class GestorRegistroResultado {
    private List<EventoSismico> eventosSismicos;
    private List<Estado> estados;
    private List<AlcanceSismo> alcancesSismo;
    private List<OrigenDeGeneracion> origenesGeneracion;
    private Empleado usuarioLogueado;
    
    
    private List<ClasificacionSismo> clasificacionesSismo;
    private Map<String, Estado> estadosCache;

    public GestorRegistroResultado() {
        this.estadosCache = new HashMap<>();
        cargarDatosDePrueba();
    }
    
    
    public void obtenerYAsignarClasificacion(EventoSismico evento) {
        if (evento == null) return;
        float profundidad = evento.getLongitudHipocentro();
        for (ClasificacionSismo clasificacion : this.clasificacionesSismo) {
            if (clasificacion.pertenece(profundidad)) {
                evento.setClasificacionSismo(clasificacion);
                return; 
            }
        }
    }
    
    public List<EventoSismico> obtenerEventosSismicosAutoDetectados() {
        List<EventoSismico> eventosValidos = new ArrayList<>();
        
        for (EventoSismico evento : eventosSismicos) {
            // El gestor le manda mensaje esAutoDetectado al Estado del evento
            if (evento.obtenerEstadoActual().isPresent()) {
                Estado estado = evento.obtenerEstadoActual().get();
                
                // El evento le manda el mensaje esAutoDetectado al Estado
                if (estado.esAutoDetectado()) {
                    // El gestor le pide los datos del evento
                    Map<String, Object> datos = evento.getDatosEventoSismico();
                    LocalDateTime fechaHora = evento.getFechaHoraOcurrencia();
                    float latitudEpicentro = evento.getLatitudEpicentro();
                    float longitudEpicentro = evento.getLongitudEpicentro();
                    float longitudHipocentro = evento.getLongitudHipocentro();
                    float valorMagnitud = evento.getValorMagnitud();
                    
                    // Validar que todos los datos requeridos estén presentes
                    if (datos != null && !datos.isEmpty() && fechaHora != null && valorMagnitud > 0 && 
                        latitudEpicentro != 0 && longitudEpicentro != 0 && longitudHipocentro != 0) {
                        eventosValidos.add(evento);
                    }
                } else if (estado.esBloqueadoEnRevision() && this.usuarioLogueado.equals(evento.getEmpleadoResponsable())) {
                    // También incluir eventos bloqueados por el usuario actual
                    eventosValidos.add(evento);
                }
            }
        }
        
        // Fuera del loop: ordenar por fecha y hora
        return ordenarPorFechaHora(eventosValidos);
    }
    
    public List<EventoSismico> ordenarPorFechaHora(List<EventoSismico> eventos) {
        if (eventos == null || eventos.isEmpty()) {
            return new ArrayList<>();
        }
        List<EventoSismico> eventosOrdenados = new ArrayList<>(eventos);
        eventosOrdenados.sort(Comparator.comparing(EventoSismico::getFechaHoraOcurrencia));
        return eventosOrdenados;
    }
    
    public void mostrarEventoOrdenados() {
        System.out.println("=== Mostrando Eventos Ordenados ===");
        List<EventoSismico> eventos = obtenerEventosSismicosAutoDetectados();
        if (eventos.isEmpty()) {
            System.out.println("No hay eventos disponibles para mostrar.");
        } else {
            for (EventoSismico evento : eventos) {
                System.out.println("- " + evento.getLocalizacionGeografica() + 
                                 " (Fecha: " + evento.getFechaHoraOcurrencia() + 
                                 ", Magnitud: " + evento.getValorMagnitud() + ")");
            }
        }
    }
    
    public void pedirSeleccionEvento() {
        System.out.println("Se solicita la selección de un evento sísmico.");
    }
    
    public void tomarSeleccionEvento(EventoSismico evento) {
        if (evento == null) return;
        if (!evento.obtenerEstadoActual().map(Estado::esAutoDetectado).orElse(false)) {
            throw new IllegalStateException("El evento ya fue tomado por otro analista o ya no está pendiente.");
        }
        bloquearEventoSismico(evento);
    }
    
    public Optional<Estado> buscarEstadoBloqueadoEnRevision() {
        // Loop para cada evento sísmico
        for (EventoSismico evento : eventosSismicos) {
            if (evento.obtenerEstadoActual().isPresent()) {
                Estado estado = evento.obtenerEstadoActual().get();
                
                // El gestor le pregunta al Estado si es ámbito EventoSismico
                if (estado.esAmbitoEventoSismico()) {
                    // Si retorna true, le pregunta a la lista de estados si esBloqueadoEnRevision
                    if (estado.esBloqueadoEnRevision()) {
                        return Optional.of(estado);
                    }
                }
            }
        }
        
        // Si no encuentra en eventos sísmicos, buscar directamente en la lista de estados
        return estados.stream()
            .filter(e -> e.esAmbitoEventoSismico() && e.esBloqueadoEnRevision())
            .findFirst();
    }

    public void bloquearEventoSismico(EventoSismico evento) {
        if (evento == null) return;
        if (!evento.obtenerEstadoActual().map(Estado::esAutoDetectado).orElse(false)) {
            throw new IllegalStateException("El evento ya fue tomado por otro analista o ya no está pendiente.");
        }
        
        // 1. Le pregunta al evento que busque su estado actual (buscarActualCE)
        Optional<CambioEstado> cambioEstadoActual = evento.buscarActualCambioEstado();
        
        // 2. Si existe, setear la fecha hora fin
        if (cambioEstadoActual.isPresent()) {
            CambioEstado cambioActual = cambioEstadoActual.get();
            cambioActual.setFechaHoraFin(LocalDateTime.now());
            System.out.println("Fecha fin establecida para el estado anterior: " + cambioActual.getFechaHoraFin());
        }
        
        // 3. Crear un nuevo CambioEstado con el estado bloqueadoEnRevision
        buscarEstadoPorNombre(Estado.EN_REVISION).ifPresent(evento::setEstado);
        evento.setEmpleadoResponsable(this.usuarioLogueado);
        System.out.println("Evento bloqueado para revisión: " + evento.getLocalizacionGeografica());
    }

    public void desbloquearEventoSismico(EventoSismico evento) {
        if (evento == null) return;
        if (!evento.obtenerEstadoActual().map(Estado::esBloqueadoEnRevision).orElse(false)) {
            return; // El evento no está en revisión, no hay nada que desbloquear
        }
        buscarEstadoPorNombre(Estado.PENDIENTE_REVISION).ifPresent(evento::setEstado);
        evento.setEmpleadoResponsable(null);
        System.out.println("Evento desbloqueado: " + evento.getLocalizacionGeografica());
    }
    
    public Map<String, Object> mostrarDatosSismicos(EventoSismico evento) {
        if (evento == null) {
            return new HashMap<>();
        }
        // Le pide al evento que busque todos sus datos sísmicos
        return evento.buscarDatosEventoSismico();
    }
    
    public void actualizarDatosEventoSismico(EventoSismico evento, float nuevoValorMagnitud, AlcanceSismo nuevoAlcance, OrigenDeGeneracion nuevoOrigen) {
        if (evento == null) return;
        if (!evento.obtenerEstadoActual().map(Estado::esBloqueadoEnRevision).orElse(false)) {
            throw new IllegalStateException("La acción no es válida: El evento debe estar 'En revisión' para ser modificado.");
        }
        evento.setMagnitud(new MagnitudRichter(evento.getNombreMagnitud(), nuevoValorMagnitud));
        evento.setAlcanceSismo(nuevoAlcance);
        evento.setOrigenDeGeneracion(nuevoOrigen);
    }
    public void confirmarEvento(EventoSismico evento) { finalizarRevision(evento, Estado.CONFIRMADO); }
    public void rechazarEvento(EventoSismico evento) { finalizarRevision(evento, Estado.RECHAZADO); }
    public void solicitarRevisionExperto(EventoSismico evento) { finalizarRevision(evento, Estado.DERIVADO_EXPERTO); }
    private void finalizarRevision(EventoSismico evento, String nombreEstadoFinal) {
        if (evento == null) return;
        if (!evento.obtenerEstadoActual().map(Estado::esBloqueadoEnRevision).orElse(false)) {
            throw new IllegalStateException("La acción no es válida: El evento debe estar 'En revisión' para ser finalizado.");
        }
        buscarEstadoPorNombre(nombreEstadoFinal).ifPresent(estadoFinal -> {
            // Registrar la fecha/hora de fin en el cambio de estado actual (SOLUCIÓN PROBLEMA 3)
            for (CambioEstado cambio : evento.obtenerHistorialEstados()) {
                if (cambio.sosActual()) {
                    cambio.setFechaHoraFin(LocalDateTime.now());
                    break;
                }
            }
            
            evento.setEstado(estadoFinal);
            evento.setEmpleadoResponsable(this.usuarioLogueado);
            System.out.println("--- Revisión Finalizada ---");
            System.out.println("Evento: " + evento.getLocalizacionGeografica());
            System.out.println("Acción: " + estadoFinal.getNombre());
            System.out.println("Usuario: " + usuarioLogueado.getNombre());
            System.out.println("Fecha de revisión: " + LocalDateTime.now());
            System.out.println("---------------------------");
        });
    }
    private Optional<Estado> buscarEstadoPorNombre(String nombre) {
        if (estadosCache.containsKey(nombre)) {
            return Optional.of(estadosCache.get(nombre));
        }
        Optional<Estado> estado = estados.stream()
            .filter(e -> e.esAmbitoEventoSismico() && nombre.equals(e.getNombre()))
            .findFirst();
        estado.ifPresent(s -> estadosCache.put(nombre, s));
        return estado;
    }
    
    public List<AlcanceSismo> obtenerAlcancesSismo() { 
        return new ArrayList<>(this.alcancesSismo); 
    }

    public List<OrigenDeGeneracion> obtenerOrigenesGeneracion() { 
        return new ArrayList<>(this.origenesGeneracion); 
    }

    public Sismograma generarSismograma(EventoSismico evento) {
        if (evento == null) {
            return null;
        }
        return evento.generarSismograma();
    }

    public Map<String, Object> llamarCUGenerarSismograma(EventoSismico evento) {
        Map<String, Object> resultado = new HashMap<>();
        
        if (evento == null) {
            resultado.put("exito", false);
            resultado.put("mensaje", "Error: El evento sísmico es nulo.");
            return resultado;
        }
        
        if (!evento.obtenerEstadoActual().map(Estado::esBloqueadoEnRevision).orElse(false)) {
            resultado.put("exito", false);
            resultado.put("mensaje", "Error: El evento debe estar 'En revisión' para generar sismograma.");
            return resultado;
        }
        
        try {
            System.out.println("=== INICIANDO GENERACIÓN DE SISMOGRAMAS ===");
            System.out.println("Evento: " + evento.getLocalizacionGeografica());
            System.out.println("Magnitud: " + evento.getValorMagnitud());
            System.out.println();
            
            // Obtener estaciones involucradas
            List<EstacionSismologica> estaciones = evento.getEstacionesInvolucradas();
            
            if (estaciones.isEmpty()) {
                resultado.put("exito", false);
                resultado.put("mensaje", "Error: No hay estaciones sismológicas registradas para este evento.");
                return resultado;
            }
            
            Map<EstacionSismologica, Sismograma> sismogramasPorEstacion = new HashMap<>();
            
            // Generar sismograma por estación
            for (EstacionSismologica estacion : estaciones) {
                System.out.println(">>> Generando sismograma para: " + estacion.getNombreEstacion() + " (" + estacion.getCodigoEstacion() + ")");
                
                // Generar sismograma general del evento
                Sismograma sismograma = evento.generarSismograma();
                sismogramasPorEstacion.put(estacion, sismograma);
                
                // Visualizar datos del sismograma para esta estación
                System.out.println("    Fecha Generación: " + sismograma.getFechaGeneracion());
                System.out.println("    Amplitudes registradas: " + sismograma.getAmplitudes().size());
                System.out.println("    Frecuencias detectadas: " + sismograma.getFrecuencias().size());
                System.out.println("    Datos del sismograma:");
                System.out.println(sismograma.obtenerDatos());
                System.out.println();
            }
            
            resultado.put("exito", true);
            resultado.put("mensaje", "Sismogramas generados exitosamente.");
            resultado.put("cantidadEstaciones", estaciones.size());
            resultado.put("sismogramasPorEstacion", sismogramasPorEstacion);
            
            System.out.println("=== GENERACIÓN DE SISMOGRAMAS COMPLETADA CON ÉXITO ===");
            System.out.println("Total de estaciones procesadas: " + estaciones.size());
            System.out.println();
            
        } catch (Exception e) {
            System.err.println("✗ Error durante la generación de sismogramas: " + e.getMessage());
            e.printStackTrace();
            resultado.put("exito", false);
            resultado.put("mensaje", "Error: " + e.getMessage());
        }
        
        return resultado;
    }

    // ===== MÉTODOS PARA VISUALIZAR MAPA =====
    public void mostrarOpcionVisualizarMapa(EventoSismico evento) {
        if (evento == null) {
            System.out.println("Error: No hay evento seleccionado para visualizar mapa.");
            return;
        }
        System.out.println("=== OPCIÓN: VISUALIZAR MAPA ===");
        System.out.println("Evento: " + evento.getLocalizacionGeografica());
        List<EstacionSismologica> estaciones = evento.getEstacionesInvolucradas();
        System.out.println("Estaciones involucradas: " + estaciones.size());
        for (EstacionSismologica estacion : estaciones) {
            System.out.println("  - " + estacion.getNombreEstacion() + 
                             " (" + estacion.getLatitud() + ", " + estacion.getLongitud() + ")");
        }
    }
    
    // ===== MÉTODOS PARA MODIFICAR DATOS DEL EVENTO =====
    public void mostrarOpcionModificarDatosEvSismico(EventoSismico evento) {
        if (evento == null) {
            System.out.println("Error: No hay evento seleccionado para modificar.");
            return;
        }
        System.out.println("=== OPCIÓN: MODIFICAR DATOS DEL EVENTO SÍSMICO ===");
        System.out.println("Evento: " + evento.getLocalizacionGeografica());
        System.out.println("Magnitud actual: " + evento.getValorMagnitud());
        System.out.println("Alcance actual: " + (evento.getAlcanceSismo() != null ? evento.getAlcanceSismo().getNombre() : "No asignado"));
        System.out.println("Origen actual: " + (evento.getOrigenDeGeneracion() != null ? evento.getOrigenDeGeneracion().getNombre() : "No asignado"));
        System.out.println("Clasificación actual: " + (evento.getClasificacionSismo() != null ? evento.getClasificacionSismo().getNombre() : "No asignado"));
    }
    
    public void tomarOpcionModificarDatosEvSismico(EventoSismico evento, float nuevoValorMagnitud, 
                                                    AlcanceSismo nuevoAlcance, OrigenDeGeneracion nuevoOrigen) {
        if (evento == null) {
            throw new IllegalArgumentException("El evento sísmico no puede ser nulo.");
        }
        
        // Validar los datos antes de modificar
        if (!validarDatosEventoSismico(nuevoValorMagnitud, nuevoAlcance, nuevoOrigen)) {
            throw new IllegalArgumentException("Los datos del evento no son válidos.");
        }
        
        // Modificar los datos del evento
        actualizarDatosEventoSismico(evento, nuevoValorMagnitud, nuevoAlcance, nuevoOrigen);
        System.out.println("✓ Datos del evento modificados exitosamente.");
    }
    
    // ===== MÉTODOS PARA ACCIONES CON EVENTO =====
    public void pedirAccionConEvento(EventoSismico evento) {
        if (evento == null) {
            System.out.println("Error: No hay evento seleccionado para tomar acción.");
            return;
        }
        System.out.println("=== ACCIONES DISPONIBLES PARA EL EVENTO ===");
        System.out.println("Evento: " + evento.getLocalizacionGeografica());
        System.out.println("1. Confirmar Evento");
        System.out.println("2. Rechazar Evento");
        System.out.println("3. Solicitar Revisión a Experto");
        System.out.println("Seleccione una opción...");
    }
    
    public void tomarAccionConEvento(EventoSismico evento, String accion) {
        if (evento == null) {
            throw new IllegalArgumentException("El evento sísmico no puede ser nulo.");
        }
        
        if (accion == null || accion.trim().isEmpty()) {
            throw new IllegalArgumentException("La acción no puede estar vacía.");
        }
        
        // Validar que la acción sea válida
        if (!validarAccionConEvento(accion)) {
            throw new IllegalArgumentException("La acción especificada no es válida.");
        }
        
        // Ejecutar la acción según sea necesario
        accion = accion.toLowerCase().trim();
        if (accion.contains("confirmar")) {
            confirmarEvento(evento);
        } else if (accion.contains("rechazar")) {
            rechazarEvento(evento);
        } else if (accion.contains("revisor") || accion.contains("experto")) {
            solicitarRevisionExperto(evento);
        }
    }
    
    // ===== MÉTODOS DE VALIDACIÓN =====
    public boolean validarDatosEventoSismico(float magnitud, AlcanceSismo alcance, OrigenDeGeneracion origen) {
        // Validar que la magnitud sea un número válido (positivo)
        if (magnitud <= 0 || Float.isNaN(magnitud) || Float.isInfinite(magnitud)) {
            System.err.println("✗ Error de validación: La magnitud debe ser un número positivo.");
            return false;
        }
        
        // Validar que el alcance no sea nulo
        if (alcance == null) {
            System.err.println("✗ Error de validación: El alcance del sismo debe ser seleccionado.");
            return false;
        }
        
        // Validar que el origen no sea nulo
        if (origen == null) {
            System.err.println("✗ Error de validación: El origen de generación debe ser seleccionado.");
            return false;
        }
        
        System.out.println("✓ Datos del evento sísmico validados correctamente.");
        return true;
    }
    
    public boolean validarAccionConEvento(String accion) {
        if (accion == null || accion.trim().isEmpty()) {
            System.err.println("✗ Error de validación: La acción no puede estar vacía.");
            return false;
        }
        
        accion = accion.toLowerCase().trim();
        
        // Verificar que la acción sea una de las válidas
        if (!accion.contains("confirmar") && !accion.contains("rechazar") && 
            !accion.contains("revisor") && !accion.contains("experto")) {
            System.err.println("✗ Error de validación: La acción '" + accion + "' no es válida.");
            System.err.println("   Acciones válidas: 'confirmar', 'rechazar', 'revisor' o 'experto'.");
            return false;
        }
        
        System.out.println("✓ Acción validada: " + accion);
        return true;
    }

    public void verMapa(EventoSismico evento) {
        if (evento == null) {
            System.out.println("No hay evento seleccionado para visualizar el mapa.");
            return;
        }
        List<EstacionSismologica> estaciones = evento.getEstacionesInvolucradas();
        System.out.println("--- Visualizando Mapa ---");
        System.out.println("Evento en: " + evento.getLocalizacionGeografica());
        System.out.println("Estaciones involucradas: " + estaciones.size());
        for (EstacionSismologica estacion : estaciones) {
            System.out.println("  - " + estacion.getNombreEstacion() + 
                             " (" + estacion.getLatitud() + ", " + estacion.getLongitud() + ")");
        }
    }

    public void validarEventosRechazados() {
        System.out.println("=== VALIDANDO ESTADOS DE EVENTOS SÍSMICOS ===");
        if (this.eventosSismicos == null || this.eventosSismicos.isEmpty()) {
            System.out.println("No hay eventos sísmicos para validar.");
            return;
        }
        
        int totalEventos = 0;
        int eventosRechazados = 0;
        
        // Loop principal: recorrer todos los eventos sísmicos
        for (EventoSismico evento : this.eventosSismicos) {
            totalEventos++;
            
            // Obtener el estado actual del evento
            if (evento.obtenerEstadoActual().isPresent()) {
                Estado estado = evento.obtenerEstadoActual().get();
                
                // Validar que el estado tenga ámbito de EventoSismico
                if (estado.esAmbitoEventoSismico()) {
                    System.out.println("\n--- Evento #" + totalEventos + " ---");
                    System.out.println("Ubicación: " + evento.getLocalizacionGeografica());
                    System.out.println("Estado: " + estado.getNombre());
                    
                    // Preguntar si el evento fue rechazado
                    if (estado.esRechazado()) {
                        System.out.println("✗ El evento ha sido RECHAZADO.");
                        eventosRechazados++;
                    } else {
                        System.out.println("✓ El evento NO ha sido rechazado. Estado: " + estado.getNombre());
                    }
                } else {
                    System.out.println("⚠ Evento #" + totalEventos + " - No tiene ámbito de EventoSismico");
                }
            } else {
                System.out.println("⚠ Evento #" + totalEventos + " - No tiene estado asignado");
            }
        }
        
        System.out.println("\n=== RESUMEN DE VALIDACIÓN ===");
        System.out.println("Total de eventos: " + totalEventos);
        System.out.println("Eventos rechazados: " + eventosRechazados);
        System.out.println("Eventos no rechazados: " + (totalEventos - eventosRechazados));
    }

    public void verificarAnalistaEnSismos() {
        System.out.println("\n=== VERIFICACIÓN DE ANALISTA EN SISMOS ===");
        
        // El Gestor le manda un mensaje a Sesion pidiendo el usuario logueado
        if (this.usuarioLogueado == null) {
            System.out.println("✗ Error: No hay usuario logueado en el gestor.");
            return;
        }
        
        System.out.println("1. Gestor solicita al usuario logueado...");
        
        // Sesion le pide a Usuario el usuario logueado (en este caso, el Empleado)
        Empleado empleado = this.usuarioLogueado;
        System.out.println("2. Se obtiene el empleado: " + empleado.getNombre() + " " + empleado.getApellido());
        
        // El Empleado accede a su Rol para verificar si es Analista en Sismos
        Rol rol = empleado.getRol();
        if (rol == null) {
            System.out.println("✗ Error: El empleado no tiene un rol asignado.");
            return;
        }
        
        System.out.println("3. Se obtiene el rol del empleado: " + rol.getNombreRol());
        
        // Se verifica si el rol es Analista en Sismos
        boolean esAnalistaEnSismos = rol.sosAnalistaEnSismos();
        System.out.println("4. Se verifica si es Analista en Sismos: " + esAnalistaEnSismos);
        
        if (esAnalistaEnSismos) {
            System.out.println("✓ El empleado " + empleado.getNombre() + " ES Analista en Sismos.");
            System.out.println("✓ Nombre del usuario: " + empleado.getNombre());
        } else {
            System.out.println("✗ El empleado " + empleado.getNombre() + " NO es Analista en Sismos.");
            System.out.println("  Su rol es: " + rol.getNombreRol());
        }
    }

    public void registrarRevisionManual() {
        System.out.println("=== Iniciando Registro de Revisión Manual ===");
        List<EventoSismico> eventosPendientes = obtenerEventosSismicosAutoDetectados();
        if (eventosPendientes.isEmpty()) {
            System.out.println("No hay eventos sísmicos autodetectados sin revisar.");
        } else {
            System.out.println("Se encontraron " + eventosPendientes.size() + " eventos pendientes de revisión.");
        }
    }

    public List<MuestraSismica> obtenerMuestrasPorSerie(SerieTemporal serie) {
        if (serie == null || serie.getMuestras() == null) {
            return new ArrayList<>();
        }
        return new ArrayList<>(serie.getMuestras());
    }

    public List<DetalleMuestraSismica> obtenerDetallesPorMuestra(MuestraSismica muestra) {
        if (muestra == null || muestra.getDetallesMuestraSismica() == null) {
            return new ArrayList<>();
        }
        return new ArrayList<>(muestra.getDetallesMuestraSismica());
    }

    public List<MuestraSismica> obtenerMuestrasPorEstacion(EventoSismico evento, EstacionSismologica estacion) {
        List<MuestraSismica> resultado = new ArrayList<>();
        if (evento == null || evento.getSeriesTemporales() == null) {
            return resultado;
        }
        for (SerieTemporal serie : evento.getSeriesTemporales()) {
            if (serie.getSismografo().getEstacion().equals(estacion)) {
                resultado.addAll(obtenerMuestrasPorSerie(serie));
            }
        }
        return resultado;
    }

    public List<DetalleMuestraSismica> obtenerDetallesPorTipo(EventoSismico evento, TipoDato tipo) {
        List<DetalleMuestraSismica> resultado = new ArrayList<>();
        if (evento == null || evento.getSeriesTemporales() == null) {
            return resultado;
        }
        for (SerieTemporal serie : evento.getSeriesTemporales()) {
            for (MuestraSismica muestra : obtenerMuestrasPorSerie(serie)) {
                for (DetalleMuestraSismica detalle : obtenerDetallesPorMuestra(muestra)) {
                    if (detalle.getTipoDato().equals(tipo)) {
                        resultado.add(detalle);
                    }
                }
            }
        }
        return resultado;
    }
    
    public String obtenerInfoMuestrasPorEstacion(EventoSismico evento) {
        if (evento == null || evento.getSeriesTemporales() == null || evento.getSeriesTemporales().isEmpty()) {
            return "El evento no tiene series temporales registradas para mostrar.";
        }
        StringBuilder resultado = new StringBuilder();
        Map<EstacionSismologica, List<SerieTemporal>> seriesPorEstacion = evento.getSeriesTemporales().stream()
                .collect(Collectors.groupingBy(serie -> serie.getSismografo().getEstacion()));
        for (Map.Entry<EstacionSismologica, List<SerieTemporal>> entry : seriesPorEstacion.entrySet()) {
            EstacionSismologica estacion = entry.getKey();
            resultado.append("--- Estación Sismológica: ").append(estacion.getNombreEstacion()).append(" ---\n");
            int contadorMuestras = 0;
            for (SerieTemporal serie : entry.getValue()) {
                if (serie.getMuestras() == null) continue;
                for (MuestraSismica muestra : serie.getMuestras()) {
                    contadorMuestras++;
                    resultado.append("\tInstante de Tiempo #").append(contadorMuestras).append(":\n");
                    if (muestra.getDetallesMuestraSismica() == null) continue;
                    for (DetalleMuestraSismica detalle : muestra.getDetallesMuestraSismica()) {
                        resultado.append("\t\t- ")
                                 .append(detalle.getTipoDato().getDenominacion()).append(": ")
                                 .append(String.format(Locale.US, "%.2f", detalle.getValor())).append(" ")
                                 .append(detalle.getTipoDato().getValorUnidadMedida()).append("\n");
                    }
                }
            }
            resultado.append("\n");
        }
        return resultado.toString();
    }
    
    public Map<String, Object> buscarMuestrasSeriesTemporales(EventoSismico evento) {
        Map<String, Object> resultados = new HashMap<>();
        
        if (evento == null || evento.getSeriesTemporales() == null || evento.getSeriesTemporales().isEmpty()) {
            return resultados;
        }
        
        List<Map<String, Object>> seriesData = new ArrayList<>();
        
        // LOOP 1: Para cada SerieTemporal del evento
        for (SerieTemporal serie : evento.getSeriesTemporales()) {
            Map<String, Object> serieData = new HashMap<>();
            
            // Le pide al evento que obtenga las muestras de la serie temporal
            List<MuestraSismica> muestras = serie.getMuestras();
            List<Map<String, Object>> muestrasData = new ArrayList<>();
            
            if (muestras != null && !muestras.isEmpty()) {
                // LOOP 2: Para cada MuestraSismica en la SerieTemporal
                for (MuestraSismica muestra : muestras) {
                    Map<String, Object> muestraData = new HashMap<>();
                    
                    // Le pide a la MuestraSismica que obtenga los detalles
                    List<DetalleMuestraSismica> detalles = muestra.getDetallesMuestraSismica();
                    List<Map<String, Object>> detallesData = new ArrayList<>();
                    
                    if (detalles != null && !detalles.isEmpty()) {
                        // LOOP 3: Para cada DetalleMuestraSismica en la MuestraSismica
                        for (DetalleMuestraSismica detalle : detalles) {
                            Map<String, Object> detalleData = new HashMap<>();
                            
                            // Le pide a DetalleMuestraSismica que obtenga los datos
                            detalleData.put("valor", detalle.getValor());
                            
                            // Le pide a TipoDato que obtenga la denominación
                            if (detalle.getTipoDato() != null) {
                                detalleData.put("denominacion", detalle.getTipoDato().getDenominacion());
                                detalleData.put("unidadMedida", detalle.getTipoDato().getValorUnidadMedida());
                            }
                            
                            detallesData.add(detalleData);
                        }
                    }
                    
                    muestraData.put("detalles", detallesData);
                    muestrasData.add(muestraData);
                }
            }
            
            serieData.put("muestras", muestrasData);
            
            // Fuera del LOOP 2: Le pide a SerieTemporal que valide con el Sismografo
            if (serie.getSismografo() != null) {
                // Le pide al Sismografo que devuelva su información
                Sismografo sismografo = serie.getSismografo();
                serieData.put("nroSismografo", sismografo.getNroSismografo());
                serieData.put("descripcionSismografo", sismografo.getDescripcion());
                
                // Le pide a la EstacionSismologica que obtenga el código
                if (sismografo.getEstacion() != null) {
                    EstacionSismologica estacion = sismografo.getEstacion();
                    serieData.put("codigoEstacion", estacion.getCodigoEstacion());
                    serieData.put("nombreEstacion", estacion.getNombreEstacion());
                    serieData.put("latitudEstacion", estacion.getLatitud());
                    serieData.put("longitudEstacion", estacion.getLongitud());
                }
            }
            
            seriesData.add(serieData);
        }
        
        resultados.put("seriesTemporales", seriesData);
        return resultados;
    }
    
    private void cargarDatosDePrueba() {
        Rol rolAnalista = new Rol("Analista en Sismos", "Responsable del análisis y revisión manual de eventos sísmicos");
        this.usuarioLogueado = new Empleado("Kevin", "Matos", "kevin@email.com", "1234567890", rolAnalista);
        this.estados = new ArrayList<>(Arrays.asList(
            new Estado("Revision", Estado.PENDIENTE_REVISION, "Evento detectado."),
            new Estado("Revision", Estado.EN_REVISION, "Evento siendo analizado."),
            new Estado("Revision", Estado.CONFIRMADO, "Evento validado."),
            new Estado("Revision", Estado.RECHAZADO, "Evento descartado."),
            new Estado("Revision", Estado.DERIVADO_EXPERTO, "Requiere análisis experto.")
        ));
        this.alcancesSismo = new ArrayList<>(Arrays.asList(
            new AlcanceSismo("Local", "Afecta un área pequeña."), 
            new AlcanceSismo("Regional", "Afecta una región extensa."),
            new AlcanceSismo("Global", "Afecta a todo el planeta.")
        ));
        
        this.origenesGeneracion = new ArrayList<>(Arrays.asList(
            new OrigenDeGeneracion("Tectónico", "Movimiento de placas."), 
            new OrigenDeGeneracion("Volcánico", "Actividad volcánica."),
            new OrigenDeGeneracion("Inducido", "Actividad humana."),
            new OrigenDeGeneracion("Intraplaca", "Deformación interna de placas.")
        ));
        this.clasificacionesSismo = new ArrayList<>(Arrays.asList(
            new ClasificacionSismo("Superficial", 0, 70),
            new ClasificacionSismo("Intermedio", 70, 300),
            new ClasificacionSismo("Profundo", 300, Float.MAX_VALUE)
        ));
        
        this.eventosSismicos = new ArrayList<>();
        Estado estadoInicial = buscarEstadoPorNombre(Estado.PENDIENTE_REVISION)
                                .orElseThrow(() -> new IllegalStateException("El estado 'Pendiente de revisión' no pudo ser encontrado."));
        
        EstacionSismologica estacionCba = new EstacionSismologica("Observatorio de Córdoba", "CBA-01", -31.4, -64.1);
        EstacionSismologica estacionMza = new EstacionSismologica("Observatorio de Mendoza", "MZA-01", -32.89, -68.85);
        EstacionSismologica estacionBsAs = new EstacionSismologica("Observatorio de Buenos Aires", "BAS-01", -34.60, -58.38);
        
        Sismografo sismografoCba = new Sismografo(1, "Sismógrafo Principal CBA", estacionCba);
        Sismografo sismografoMza = new Sismografo(2, "Sismógrafo Principal MZA", estacionMza);
        Sismografo sismografoBsAs = new Sismografo(3, "Sismógrafo Principal BAS", estacionBsAs);
        
        TipoDato tipoVelocidad = new TipoDato("Velocidad de onda", "km/s");
        TipoDato tipoFrecuencia = new TipoDato("Frecuencia de onda", "Hz");
        TipoDato tipoAmplitud = new TipoDato("Amplitud de onda", "mm");
        
        // EVENTO 1: Córdoba - Leve
        EventoSismico evento1 = new EventoSismico(estadoInicial);
        evento1.setFechaHoraOcurrencia(LocalDateTime.of(2025, 10, 14, 21, 30, 16));
        evento1.setLatitudEpicentro(-31.4135f);
        evento1.setLongitudEpicentro(-64.1810f);
        evento1.setLongitudHipocentro(35.0f); 
        evento1.setMagnitud(new MagnitudRichter("Leve", 3.5f));
        evento1.setAlcanceSismo(this.alcancesSismo.get(0));
        evento1.setOrigenDeGeneracion(this.origenesGeneracion.get(0));
        
        SerieTemporal serie1 = new SerieTemporal(sismografoCba, "Normal", evento1.getFechaHoraOcurrencia(), 100f);
        MuestraSismica muestra1 = new MuestraSismica();
        muestra1.getDetallesMuestraSismica().add(new DetalleMuestraSismica(5.5f, tipoVelocidad));
        muestra1.getDetallesMuestraSismica().add(new DetalleMuestraSismica(3.2f, tipoFrecuencia));
        serie1.agregarMuestra(muestra1);
        evento1.getSeriesTemporales().add(serie1);
        this.eventosSismicos.add(evento1);
        
        // EVENTO 2: Mendoza - Moderado
        EventoSismico evento2 = new EventoSismico(estadoInicial);
        evento2.setFechaHoraOcurrencia(LocalDateTime.of(2025, 10, 15, 0, 30, 16));
        evento2.setLatitudEpicentro(-32.8895f);
        evento2.setLongitudEpicentro(-68.8458f);
        evento2.setLongitudHipocentro(150.0f); 
        evento2.setMagnitud(new MagnitudRichter("Moderado", 4.8f));
        evento2.setAlcanceSismo(this.alcancesSismo.get(1));
        evento2.setOrigenDeGeneracion(this.origenesGeneracion.get(0));
        
        SerieTemporal serie2 = new SerieTemporal(sismografoMza, "Normal", evento2.getFechaHoraOcurrencia(), 150f);
        MuestraSismica muestra2_1 = new MuestraSismica();
        muestra2_1.getDetallesMuestraSismica().add(new DetalleMuestraSismica(8.3f, tipoVelocidad));
        muestra2_1.getDetallesMuestraSismica().add(new DetalleMuestraSismica(4.1f, tipoFrecuencia));
        muestra2_1.getDetallesMuestraSismica().add(new DetalleMuestraSismica(12.5f, tipoAmplitud));
        serie2.agregarMuestra(muestra2_1);
        
        MuestraSismica muestra2_2 = new MuestraSismica();
        muestra2_2.getDetallesMuestraSismica().add(new DetalleMuestraSismica(7.9f, tipoVelocidad));
        muestra2_2.getDetallesMuestraSismica().add(new DetalleMuestraSismica(3.8f, tipoFrecuencia));
        serie2.agregarMuestra(muestra2_2);
        
        evento2.getSeriesTemporales().add(serie2);
        this.eventosSismicos.add(evento2);
        
        // EVENTO 3: Buenos Aires - Leve
        EventoSismico evento3 = new EventoSismico(estadoInicial);
        evento3.setFechaHoraOcurrencia(LocalDateTime.of(2025, 10, 15, 8, 45, 22));
        evento3.setLatitudEpicentro(-34.6037f);
        evento3.setLongitudEpicentro(-58.3816f);
        evento3.setLongitudHipocentro(20.0f); 
        evento3.setMagnitud(new MagnitudRichter("Leve", 2.9f));
        evento3.setAlcanceSismo(this.alcancesSismo.get(0));
        evento3.setOrigenDeGeneracion(this.origenesGeneracion.get(3));
        
        SerieTemporal serie3 = new SerieTemporal(sismografoBsAs, "Normal", evento3.getFechaHoraOcurrencia(), 80f);
        MuestraSismica muestra3 = new MuestraSismica();
        muestra3.getDetallesMuestraSismica().add(new DetalleMuestraSismica(4.2f, tipoVelocidad));
        muestra3.getDetallesMuestraSismica().add(new DetalleMuestraSismica(2.8f, tipoFrecuencia));
        serie3.agregarMuestra(muestra3);
        evento3.getSeriesTemporales().add(serie3);
        this.eventosSismicos.add(evento3);
        
        // EVENTO 4: Mendoza - Fuerte (Volcánico)
        EventoSismico evento4 = new EventoSismico(estadoInicial);
        evento4.setFechaHoraOcurrencia(LocalDateTime.of(2025, 10, 16, 14, 15, 5));
        evento4.setLatitudEpicentro(-32.9505f);
        evento4.setLongitudEpicentro(-70.2708f);
        evento4.setLongitudHipocentro(8.0f); 
        evento4.setMagnitud(new MagnitudRichter("Fuerte", 5.6f));
        evento4.setAlcanceSismo(this.alcancesSismo.get(2));
        evento4.setOrigenDeGeneracion(this.origenesGeneracion.get(1));
        
        SerieTemporal serie4a = new SerieTemporal(sismografoMza, "Normal", evento4.getFechaHoraOcurrencia(), 200f);
        MuestraSismica muestra4a_1 = new MuestraSismica();
        muestra4a_1.getDetallesMuestraSismica().add(new DetalleMuestraSismica(12.7f, tipoVelocidad));
        muestra4a_1.getDetallesMuestraSismica().add(new DetalleMuestraSismica(5.3f, tipoFrecuencia));
        muestra4a_1.getDetallesMuestraSismica().add(new DetalleMuestraSismica(25.8f, tipoAmplitud));
        serie4a.agregarMuestra(muestra4a_1);
        
        MuestraSismica muestra4a_2 = new MuestraSismica();
        muestra4a_2.getDetallesMuestraSismica().add(new DetalleMuestraSismica(11.5f, tipoVelocidad));
        muestra4a_2.getDetallesMuestraSismica().add(new DetalleMuestraSismica(4.9f, tipoFrecuencia));
        serie4a.agregarMuestra(muestra4a_2);
        
        evento4.getSeriesTemporales().add(serie4a);
        this.eventosSismicos.add(evento4);
        
        // EVENTO 5: Córdoba - Moderado
        EventoSismico evento5 = new EventoSismico(estadoInicial);
        evento5.setFechaHoraOcurrencia(LocalDateTime.of(2025, 10, 17, 3, 20, 44));
        evento5.setLatitudEpicentro(-31.2667f);
        evento5.setLongitudEpicentro(-64.2667f);
        evento5.setLongitudHipocentro(85.0f); 
        evento5.setMagnitud(new MagnitudRichter("Moderado", 4.2f));
        evento5.setAlcanceSismo(this.alcancesSismo.get(1));
        evento5.setOrigenDeGeneracion(this.origenesGeneracion.get(0));
        
        SerieTemporal serie5 = new SerieTemporal(sismografoCba, "Normal", evento5.getFechaHoraOcurrencia(), 120f);
        MuestraSismica muestra5_1 = new MuestraSismica();
        muestra5_1.getDetallesMuestraSismica().add(new DetalleMuestraSismica(6.8f, tipoVelocidad));
        muestra5_1.getDetallesMuestraSismica().add(new DetalleMuestraSismica(3.5f, tipoFrecuencia));
        muestra5_1.getDetallesMuestraSismica().add(new DetalleMuestraSismica(8.9f, tipoAmplitud));
        serie5.agregarMuestra(muestra5_1);
        
        MuestraSismica muestra5_2 = new MuestraSismica();
        muestra5_2.getDetallesMuestraSismica().add(new DetalleMuestraSismica(6.3f, tipoVelocidad));
        muestra5_2.getDetallesMuestraSismica().add(new DetalleMuestraSismica(3.2f, tipoFrecuencia));
        serie5.agregarMuestra(muestra5_2);
        
        evento5.getSeriesTemporales().add(serie5);
        this.eventosSismicos.add(evento5);
        
        // EVENTO 6: Buenos Aires - Moderado Profundo
        EventoSismico evento6 = new EventoSismico(estadoInicial);
        evento6.setFechaHoraOcurrencia(LocalDateTime.of(2025, 10, 17, 18, 55, 30));
        evento6.setLatitudEpicentro(-33.8688f);
        evento6.setLongitudEpicentro(-59.5265f);
        evento6.setLongitudHipocentro(250.0f); 
        evento6.setMagnitud(new MagnitudRichter("Moderado", 4.5f));
        evento6.setAlcanceSismo(this.alcancesSismo.get(1));
        evento6.setOrigenDeGeneracion(this.origenesGeneracion.get(3));
        
        SerieTemporal serie6a = new SerieTemporal(sismografoBsAs, "Normal", evento6.getFechaHoraOcurrencia(), 140f);
        MuestraSismica muestra6a = new MuestraSismica();
        muestra6a.getDetallesMuestraSismica().add(new DetalleMuestraSismica(7.4f, tipoVelocidad));
        muestra6a.getDetallesMuestraSismica().add(new DetalleMuestraSismica(3.9f, tipoFrecuencia));
        muestra6a.getDetallesMuestraSismica().add(new DetalleMuestraSismica(11.2f, tipoAmplitud));
        serie6a.agregarMuestra(muestra6a);
        
        evento6.getSeriesTemporales().add(serie6a);
        this.eventosSismicos.add(evento6);
    }
}
