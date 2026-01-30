package com.example.controladores;

import com.example.modelo.*;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
public class PantallaRegistrarResultadoController {
    @FXML private TableView<EventoSismico> tablaEventos;
    @FXML private TableColumn<EventoSismico, LocalDateTime> colFecha;
    @FXML private TableColumn<EventoSismico, Float> colLatitud;
    @FXML private TableColumn<EventoSismico, Float> colLongitud;
    @FXML private TableColumn<EventoSismico, Float> colProfundidad;
    @FXML private TableColumn<EventoSismico, String> colMagnitud;
    @FXML private TableColumn<EventoSismico, String> colEstado;
    @FXML private TextField txtMagnitudValor;
    @FXML private ComboBox<AlcanceSismo> cmbAlcanceSismo;
    @FXML private ComboBox<OrigenDeGeneracion> cmbOrigenGeneracion;
    @FXML private TextField txtClasificacion;
    @FXML private TextArea txtAreaMuestras;
    @FXML private Button btnConfirmar, btnRechazar, btnSolicitarRevision, btnActualizarDatos, btnGenerarSismograma, btnVerMapa;
    private GestorRegistroResultado gestor;
    private EventoSismico eventoSeleccionado;
    private EventoSismico eventoAnterior;
    @FXML
    public void initialize() {
        System.out.println("--- El Controlador se ha iniciado correctamente! ---");
        this.gestor = new GestorRegistroResultado();
        configurarTabla();
        cargarCombos();
        configurarListenerTabla();
        limpiarDetalles();
        refrescarTabla();
    }
    
    private void configurarTabla() {
        // Fecha y Hora
        colFecha.setCellValueFactory(new PropertyValueFactory<>("fechaHoraOcurrencia"));
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
        colFecha.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(LocalDateTime item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : formatter.format(item));
            }
        });
        
        // Latitud Epicentro
        colLatitud.setCellValueFactory(cellData -> 
            javafx.beans.binding.Bindings.createObjectBinding(
                () -> cellData.getValue().getLatitudEpicentro()
            ));
        colLatitud.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(Float item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : String.format("%.4f", item));
            }
        });
        
        // Longitud Epicentro
        colLongitud.setCellValueFactory(cellData -> 
            javafx.beans.binding.Bindings.createObjectBinding(
                () -> cellData.getValue().getLongitudEpicentro()
            ));
        colLongitud.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(Float item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : String.format("%.4f", item));
            }
        });
        
        // Profundidad (Longitud Hipocentro)
        colProfundidad.setCellValueFactory(cellData -> 
            javafx.beans.binding.Bindings.createObjectBinding(
                () -> cellData.getValue().getLongitudHipocentro()
            ));
        colProfundidad.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(Float item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : String.format("%.2f km", item));
            }
        });
        
        // Magnitud
        colMagnitud.setCellValueFactory(cellData -> 
            new SimpleStringProperty(cellData.getValue().getMagnitud() != null ? 
                cellData.getValue().getMagnitud().toString() : "N/A"));
        
        // Estado Actual
        colEstado.setCellValueFactory(cellData -> 
            new SimpleStringProperty(cellData.getValue().obtenerEstadoActual()
                .map(Estado::getNombre).orElse("N/A")));
    }
    private void configurarListenerTabla() {
        tablaEventos.getSelectionModel().selectedItemProperty().addListener(
            (obs, oldSelection, newSelection) -> {
                if (newSelection != null) {
                    try {
                        // Desbloquear el evento anterior si existía
                        if (eventoAnterior != null && 
                            eventoAnterior.obtenerEstadoActual().map(Estado::esBloqueadoEnRevision).orElse(false)) {
                            gestor.desbloquearEventoSismico(eventoAnterior);
                            System.out.println("✓ Evento anterior desbloqueado: " + eventoAnterior.getLocalizacionGeografica());
                        }
                        
                        // Asignar el nuevo evento seleccionado
                        this.eventoSeleccionado = newSelection;
                        
                        // Bloquear el nuevo evento si está en estado "Pendiente de revisión"
                        if (eventoSeleccionado.obtenerEstadoActual().map(Estado::pendienteDeRevision).orElse(false)) {
                            gestor.bloquearEventoSismico(this.eventoSeleccionado);
                            System.out.println("✓ Evento bloqueado en revisión: " + eventoSeleccionado.getLocalizacionGeografica());
                        }
                        
                        // Guardar el evento anterior para la próxima selección
                        this.eventoAnterior = this.eventoSeleccionado;
                        
                        // REFRESCAR LA TABLA para que se vea el cambio de estado
                        tablaEventos.refresh();
                        System.out.println("✓ Tabla refrescada");
                        
                        // Mostrar detalles del evento seleccionado
                        mostrarDetalles();
                        
                    } catch (IllegalStateException e) {
                        System.err.println("✗ Error: " + e.getMessage());
                        mostrarAlerta(Alert.AlertType.ERROR, "Acción no válida", e.getMessage());
                    } catch (Exception e) {
                        System.err.println("✗ Error inesperado: " + e.getMessage());
                        e.printStackTrace();
                    }
                }
            });
    }
    private void refrescarTabla() {
        List<EventoSismico> eventos = gestor.obtenerEventosSismicosAutoDetectados();
        tablaEventos.setItems(FXCollections.observableArrayList(eventos));
        limpiarDetalles();
    }
    private void mostrarDetalles() {
        if (eventoSeleccionado == null) return;
        
        try {
            System.out.println("Mostrando detalles del evento: " + eventoSeleccionado.getLocalizacionGeografica());
            
            // Obtener y asignar clasificación
            gestor.obtenerYAsignarClasificacion(eventoSeleccionado);
            
            // Llenar campos de texto
            txtMagnitudValor.setText(String.valueOf(eventoSeleccionado.getValorMagnitud()));
            
            // Llenar combo de Alcance (SIN setValue para evitar listeners)
            cmbAlcanceSismo.getSelectionModel().clearSelection();
            if (eventoSeleccionado.getAlcanceSismo() != null) {
                cmbAlcanceSismo.getSelectionModel().select(eventoSeleccionado.getAlcanceSismo());
            }
            
            // Llenar combo de Origen (SIN setValue para evitar listeners)
            cmbOrigenGeneracion.getSelectionModel().clearSelection();
            if (eventoSeleccionado.getOrigenDeGeneracion() != null) {
                cmbOrigenGeneracion.getSelectionModel().select(eventoSeleccionado.getOrigenDeGeneracion());
            }
            
            // Llenar clasificación
            if (eventoSeleccionado.getClasificacionSismo() != null) {
                txtClasificacion.setText(eventoSeleccionado.getClasificacionSismo().getNombre());
            } else {
                txtClasificacion.setText("Calculada por profundidad");
            }
            
            // Llenar muestras de series temporales
            String infoMuestras = gestor.obtenerInfoMuestrasPorEstacion(eventoSeleccionado);
            txtAreaMuestras.setText(infoMuestras);
            
            // Habilitar controles si el evento está en revisión
            boolean estaEnRevision = eventoSeleccionado.obtenerEstadoActual()
                .map(Estado::esBloqueadoEnRevision).orElse(false);
            
            // Habilitar solo si está bloqueado en revisión
            txtMagnitudValor.setDisable(!estaEnRevision);
            cmbAlcanceSismo.setDisable(!estaEnRevision);
            cmbOrigenGeneracion.setDisable(!estaEnRevision);
            btnActualizarDatos.setDisable(!estaEnRevision);
            btnGenerarSismograma.setDisable(!estaEnRevision);
            btnVerMapa.setDisable(!estaEnRevision);
            btnConfirmar.setDisable(!estaEnRevision);
            btnRechazar.setDisable(!estaEnRevision);
            btnSolicitarRevision.setDisable(!estaEnRevision);
            
            System.out.println("Estado del evento: " + eventoSeleccionado.obtenerEstadoActual().map(Estado::getNombre).orElse("N/A"));
            System.out.println("Controles habilitados: " + estaEnRevision);
        } catch (Exception e) {
            System.err.println("Error al mostrar detalles: " + e.getMessage());
            e.printStackTrace();
        }
    }
    
    @FXML private void tomarAccionConfirmar() { 
        if (eventoSeleccionado != null) {
            try {
                // Validar que existan magnitud, alcance y origen ANTES de confirmar (CU 23 - Paso 12)
                float magnitud = eventoSeleccionado.getValorMagnitud();
                AlcanceSismo alcance = eventoSeleccionado.getAlcanceSismo();
                OrigenDeGeneracion origen = eventoSeleccionado.getOrigenDeGeneracion();
                
                if (!gestor.validarDatosEventoSismico(magnitud, alcance, origen)) {
                    mostrarAlerta(Alert.AlertType.ERROR, "Error de validación", 
                                 "Magnitud, alcance y origen son datos obligatorios para confirmar el evento.");
                    return;
                }
                
                // Proceder con la confirmación si la validación es exitosa
                gestor.pedirAccionConEvento(eventoSeleccionado);
                gestor.tomarAccionConEvento(eventoSeleccionado, "confirmar");
                mostrarAlerta(Alert.AlertType.INFORMATION, "Evento Confirmado", 
                             "El evento ha sido confirmado exitosamente.");
                eventoAnterior = null;
                refrescarTabla();
            } catch (IllegalArgumentException e) {
                mostrarAlerta(Alert.AlertType.ERROR, "Error de validación", e.getMessage());
            } catch (Exception e) {
                mostrarAlerta(Alert.AlertType.ERROR, "Error", e.getMessage());
            }
        }
    }
    
    @FXML private void tomarAccionRechazar() { 
        if (eventoSeleccionado != null) {
            try {
                // Validar que existan magnitud, alcance y origen ANTES de rechazar (CU 23 - Paso 12)
                float magnitud = eventoSeleccionado.getValorMagnitud();
                AlcanceSismo alcance = eventoSeleccionado.getAlcanceSismo();
                OrigenDeGeneracion origen = eventoSeleccionado.getOrigenDeGeneracion();
                
                if (!gestor.validarDatosEventoSismico(magnitud, alcance, origen)) {
                    mostrarAlerta(Alert.AlertType.ERROR, "Error de validación", 
                                 "Magnitud, alcance y origen son datos obligatorios para rechazar el evento.");
                    return;
                }
                
                // Proceder con el rechazo si la validación es exitosa
                gestor.pedirAccionConEvento(eventoSeleccionado);
                gestor.tomarAccionConEvento(eventoSeleccionado, "rechazar");
                mostrarAlerta(Alert.AlertType.INFORMATION, "Evento Rechazado", 
                             "El evento ha sido rechazado exitosamente.");
                eventoAnterior = null;
                refrescarTabla();
            } catch (IllegalArgumentException e) {
                mostrarAlerta(Alert.AlertType.ERROR, "Error de validación", e.getMessage());
            } catch (Exception e) {
                mostrarAlerta(Alert.AlertType.ERROR, "Error", e.getMessage());
            }
        }
    }
    
    @FXML private void tomarAccionSolicitarRevision() { 
        if (eventoSeleccionado != null) {
            try {
                // Validar que existan magnitud, alcance y origen ANTES de solicitar revisión (CU 23 - Paso 12)
                float magnitud = eventoSeleccionado.getValorMagnitud();
                AlcanceSismo alcance = eventoSeleccionado.getAlcanceSismo();
                OrigenDeGeneracion origen = eventoSeleccionado.getOrigenDeGeneracion();
                
                if (!gestor.validarDatosEventoSismico(magnitud, alcance, origen)) {
                    mostrarAlerta(Alert.AlertType.ERROR, "Error de validación", 
                                 "Magnitud, alcance y origen son datos obligatorios para solicitar revisión.");
                    return;
                }
                
                // Proceder con la solicitud de revisión si la validación es exitosa
                gestor.pedirAccionConEvento(eventoSeleccionado);
                gestor.tomarAccionConEvento(eventoSeleccionado, "experto");
                mostrarAlerta(Alert.AlertType.INFORMATION, "Revisión Solicitada", 
                             "Se ha solicitado revisión de experto para este evento.");
                eventoAnterior = null;
                refrescarTabla();
            } catch (IllegalArgumentException e) {
                mostrarAlerta(Alert.AlertType.ERROR, "Error de validación", e.getMessage());
            } catch (Exception e) {
                mostrarAlerta(Alert.AlertType.ERROR, "Error", e.getMessage());
            }
        }
    }
    @FXML private void actualizarDatosEvento() {
        if (eventoSeleccionado == null) {
            mostrarAlerta(Alert.AlertType.WARNING, "Sin selección", "Debe seleccionar un evento.");
            return;
        }
        
        try {
            float nuevoValorMagnitud = Float.parseFloat(txtMagnitudValor.getText());
            AlcanceSismo nuevoAlcance = cmbAlcanceSismo.getValue();
            OrigenDeGeneracion nuevoOrigen = cmbOrigenGeneracion.getValue();
            
            // Mostrar la opción de modificar datos
            gestor.mostrarOpcionModificarDatosEvSismico(eventoSeleccionado);
            
            // Tomar la opción de modificar con validación
            gestor.tomarOpcionModificarDatosEvSismico(eventoSeleccionado, nuevoValorMagnitud, nuevoAlcance, nuevoOrigen);
            
            mostrarAlerta(Alert.AlertType.INFORMATION, "Éxito", 
                         "Los datos del evento han sido actualizados correctamente.");
            
            // Refrescar la tabla para mostrar los cambios
            tablaEventos.refresh();
            mostrarDetalles();
            
        } catch (NumberFormatException e) {
            mostrarAlerta(Alert.AlertType.ERROR, "Error de Formato", 
                         "El valor de la magnitud debe ser un número válido (ej: 3.5).");
        } catch (IllegalStateException e) {
            mostrarAlerta(Alert.AlertType.ERROR, "Acción no válida", e.getMessage());
        } catch (IllegalArgumentException e) {
            mostrarAlerta(Alert.AlertType.ERROR, "Datos inválidos", e.getMessage());
        } catch (Exception e) {
            mostrarAlerta(Alert.AlertType.ERROR, "Error", 
                         "Ocurrió un error al actualizar los datos: " + e.getMessage());
        }
    }
    
    private void cargarCombos() {
        cmbAlcanceSismo.setItems(FXCollections.observableArrayList(gestor.obtenerAlcancesSismo()));
        cmbOrigenGeneracion.setItems(FXCollections.observableArrayList(gestor.obtenerOrigenesGeneracion()));
        
        // Establecer ancho máximo para las listas desplegables
        cmbAlcanceSismo.setPrefWidth(300.0);
        cmbAlcanceSismo.setMaxWidth(300.0);
        cmbOrigenGeneracion.setPrefWidth(300.0);
        cmbOrigenGeneracion.setMaxWidth(300.0);
    }
    private void limpiarDetalles() {
        txtMagnitudValor.clear();
        cmbAlcanceSismo.getSelectionModel().clearSelection();
        cmbOrigenGeneracion.getSelectionModel().clearSelection();
        txtClasificacion.clear();
        txtAreaMuestras.clear();
        habilitarControles(false);
    }
    private void habilitarControles(boolean habilitar) {
        txtMagnitudValor.setDisable(!habilitar);
        cmbAlcanceSismo.setDisable(!habilitar);
        cmbOrigenGeneracion.setDisable(!habilitar);
        txtClasificacion.setDisable(true); 
        btnActualizarDatos.setDisable(!habilitar);
        btnGenerarSismograma.setDisable(!habilitar);
        btnVerMapa.setDisable(!habilitar);
        btnConfirmar.setDisable(!habilitar);
        btnRechazar.setDisable(!habilitar);
        btnSolicitarRevision.setDisable(!habilitar);
    }
    
    public void tomarSeleccionEvento() {
        if (eventoSeleccionado != null) {
            System.out.println("La pantalla recibe la selección del evento: " + eventoSeleccionado.getLocalizacionGeografica());
            gestor.tomarSeleccionEvento(eventoSeleccionado);
            mostrarAlerta(Alert.AlertType.INFORMATION, "Evento Seleccionado", 
                         "El evento ha sido seleccionado y bloqueado para revisión.");
            mostrarDetalles();
        } else {
            mostrarAlerta(Alert.AlertType.WARNING, "Sin Selección", 
                         "Debe seleccionar un evento de la tabla.");
        }
    }
    
    public void mostrarDatosSismicos() {
        if (eventoSeleccionado == null) {
            mostrarAlerta(Alert.AlertType.WARNING, "Sin Selección", 
                         "Debe seleccionar un evento para mostrar sus datos sísmicos.");
            return;
        }
        
        // Le pide al gestor que obtenga los datos sísmicos del evento
        Map<String, Object> datosEventoSismico = gestor.mostrarDatosSismicos(eventoSeleccionado);
        
        // Mostrar los datos en la interfaz
        StringBuilder mensaje = new StringBuilder();
        mensaje.append("=== Datos Sísmicos del Evento ===\n\n");
        
        if (datosEventoSismico.containsKey("numeroMagnitud")) {
            mensaje.append("Magnitud: ").append(datosEventoSismico.get("numeroMagnitud")).append("\n");
        }
        
        if (datosEventoSismico.containsKey("nombreAlcanceSismo")) {
            mensaje.append("Alcance Sísmico: ").append(datosEventoSismico.get("nombreAlcanceSismo")).append("\n");
        }
        
        if (datosEventoSismico.containsKey("nombreClasificacionSismo")) {
            mensaje.append("Clasificación: ").append(datosEventoSismico.get("nombreClasificacionSismo")).append("\n");
        }
        
        if (datosEventoSismico.containsKey("seriesTemporales")) {
            Object series = datosEventoSismico.get("seriesTemporales");
            if (series instanceof List) {
                List<?> seriesList = (List<?>) series;
                mensaje.append("Series Temporales: ").append(seriesList.size()).append("\n");
                for (Object serie : seriesList) {
                    mensaje.append("  - ").append(serie.toString()).append("\n");
                }
            }
        }
        
        mostrarAlerta(Alert.AlertType.INFORMATION, "Datos Sísmicos", mensaje.toString());
    }
    
    @FXML private void generarSismograma() { 
        mostrarAlerta(Alert.AlertType.INFORMATION, "Funcionalidad no implementada", "Se llama al CU 'Generar Sismograma'.");
    }
    
    @FXML private void verMapa() { 
        if (eventoSeleccionado == null) {
            mostrarAlerta(Alert.AlertType.WARNING, "Sin selección", "Debe seleccionar un evento.");
            return;
        }
        gestor.mostrarOpcionVisualizarMapa(eventoSeleccionado);
        mostrarAlerta(Alert.AlertType.INFORMATION, "Mapa del Evento", 
                     "Se mostrará el mapa del evento sísmico con sus estaciones.");
    }
    
    public Map<String, Object> obtenerMuestrasSeriesTemporales(EventoSismico evento) {
        if (evento == null) {
            return new HashMap<>();
        }
        return gestor.buscarMuestrasSeriesTemporales(evento);
    }
    
    private void mostrarAlerta(Alert.AlertType type, String title, String message) {
        Alert alert = new Alert(type);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }
}
