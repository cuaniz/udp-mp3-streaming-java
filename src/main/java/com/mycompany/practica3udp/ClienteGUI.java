package com.mycompany.practica3udp;

import java.net.*;
import java.io.*;
import javax.swing.*;
import java.awt.*;
import javazoom.jl.player.Player;
import javazoom.jl.decoder.JavaLayerException;

/**
 *
 * @author axele
 */
public class ClienteGUI extends JFrame {
    
    // Componentes de la interfaz
    private JTextField txtIP, txtPuerto;
    private JButton btnConectar, btnDescargar, btnDetener;
    private JList<String> listaCanciones;
    private DefaultListModel<String> modeloLista;
    private JProgressBar barraProgreso;
    private JTextArea txtLog;
    private JLabel lblArtista, lblAlbum, lblBitrate, lblDuracion;
    
    // Red
    private DatagramSocket cl;
    private InetAddress dst;
    private int pto;
    private Player playerActual;
    private Thread reproductor;
    
    // Datos de canciones
    private String[] canciones;
    
    public ClienteGUI(){
        super("Practica 3 UDP - Streaming con Hilos y Pipes");
        initComponents();
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(600, 720);
        setLocationRelativeTo(null);
    }//constructor
    
    private void initComponents(){
        JPanel main = new JPanel(new BorderLayout(8,8));
        main.setBorder(BorderFactory.createEmptyBorder(10,10,10,10));
        
        // === PANEL SUPERIOR: Conexion ===
        JPanel panelConexion = new JPanel(new FlowLayout(FlowLayout.LEFT,5,5));
        panelConexion.setBorder(BorderFactory.createTitledBorder("Servidor"));
        panelConexion.add(new JLabel("IP:"));
        txtIP = new JTextField("127.0.0.1",10);
        panelConexion.add(txtIP);
        panelConexion.add(new JLabel("Puerto:"));
        txtPuerto = new JTextField("9999",5);
        panelConexion.add(txtPuerto);
        btnConectar = new JButton("Obtener Catalogo");
        panelConexion.add(btnConectar);
        main.add(panelConexion, BorderLayout.NORTH);
        
        // === PANEL CENTRAL ===
        JPanel panelCentral = new JPanel(new BorderLayout(5,5));
        
        // Lista de canciones
        JPanel panelLista = new JPanel(new BorderLayout(5,5));
        panelLista.setBorder(BorderFactory.createTitledBorder("Canciones Disponibles"));
        modeloLista = new DefaultListModel<>();
        listaCanciones = new JList<>(modeloLista);
        listaCanciones.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        listaCanciones.setFont(new Font("Monospaced",Font.PLAIN,13));
        listaCanciones.addListSelectionListener(e -> {
            if(!e.getValueIsAdjusting() && listaCanciones.getSelectedIndex()>=0){
                solicitarMetadatos(listaCanciones.getSelectedValue());
            }//if
        });
        JScrollPane scrollLista = new JScrollPane(listaCanciones);
        scrollLista.setPreferredSize(new Dimension(550,120));
        panelLista.add(scrollLista, BorderLayout.CENTER);
        panelCentral.add(panelLista, BorderLayout.NORTH);
        
        // Panel de metadatos
        JPanel panelMeta = new JPanel(new GridLayout(2,2,5,3));
        panelMeta.setBorder(BorderFactory.createTitledBorder("Metadatos MP3"));
        lblArtista = new JLabel("Artista: -");
        lblAlbum = new JLabel("Album: -");
        lblBitrate = new JLabel("Bitrate: -");
        lblDuracion = new JLabel("Duracion: -");
        lblArtista.setFont(new Font("SansSerif",Font.PLAIN,12));
        lblAlbum.setFont(new Font("SansSerif",Font.PLAIN,12));
        lblBitrate.setFont(new Font("SansSerif",Font.PLAIN,12));
        lblDuracion.setFont(new Font("SansSerif",Font.PLAIN,12));
        panelMeta.add(lblArtista);
        panelMeta.add(lblAlbum);
        panelMeta.add(lblBitrate);
        panelMeta.add(lblDuracion);
        panelCentral.add(panelMeta, BorderLayout.CENTER);
        
        // Progreso + botones
        JPanel panelAcciones = new JPanel(new BorderLayout(5,5));
        barraProgreso = new JProgressBar(0,100);
        barraProgreso.setStringPainted(true);
        barraProgreso.setString("Seleccione una cancion");
        panelAcciones.add(barraProgreso, BorderLayout.NORTH);
        
        JPanel panelBotones = new JPanel(new FlowLayout(FlowLayout.CENTER,10,5));
        btnDescargar = new JButton("Descargar y Reproducir (Streaming)");
        btnDescargar.setEnabled(false);
        btnDetener = new JButton("Detener");
        btnDetener.setEnabled(false);
        panelBotones.add(btnDescargar);
        panelBotones.add(btnDetener);
        panelAcciones.add(panelBotones, BorderLayout.CENTER);
        panelCentral.add(panelAcciones, BorderLayout.SOUTH);
        
        main.add(panelCentral, BorderLayout.CENTER);
        
        // === PANEL INFERIOR: Log ===
        JPanel panelLog = new JPanel(new BorderLayout());
        panelLog.setBorder(BorderFactory.createTitledBorder("Registro (Hilos)"));
        txtLog = new JTextArea(12,50);
        txtLog.setEditable(false);
        txtLog.setFont(new Font("Monospaced",Font.PLAIN,11));
        panelLog.add(new JScrollPane(txtLog), BorderLayout.CENTER);
        main.add(panelLog, BorderLayout.SOUTH);
        
        setContentPane(main);
        
        // Listeners
        btnConectar.addActionListener(e -> conectar());
        btnDescargar.addActionListener(e -> descargarYReproducir());
        btnDetener.addActionListener(e -> detener());
    }//initComponents
    
    private void log(String msg){
        SwingUtilities.invokeLater(() -> {
            txtLog.append(msg+"\n");
            txtLog.setCaretPosition(txtLog.getDocument().getLength());
        });
    }//log
    
    private void conectar(){
        try{
            String ip = txtIP.getText().trim();
            pto = Integer.parseInt(txtPuerto.getText().trim());
            dst = InetAddress.getByName(ip);
            
            if(cl!=null && !cl.isClosed()) cl.close();
            cl = new DatagramSocket();
            
            log("Conectando a "+ip+":"+pto+"...");
            byte[] bcat = "CATALOGO".getBytes();
            cl.send(new DatagramPacket(bcat,bcat.length,dst,pto));
            
            cl.setSoTimeout(5000);
            byte[] resp = new byte[65535];
            DatagramPacket pr = new DatagramPacket(resp,resp.length);
            cl.receive(pr);
            
            String catalogo = new String(pr.getData(),0,pr.getLength());
            if(catalogo.startsWith("ERROR:")){
                log("Error: "+catalogo);
                return;
            }//if
            
            canciones = catalogo.split("\\|");
            modeloLista.clear();
            for(String c : canciones){
                modeloLista.addElement(c);
            }//for
            
            log("Catalogo recibido: "+canciones.length+" canciones");
            btnDescargar.setEnabled(true);
            barraProgreso.setString("Seleccione una cancion");
            barraProgreso.setValue(0);
            
            // Limpiar metadatos
            lblArtista.setText("Artista: -");
            lblAlbum.setText("Album: -");
            lblBitrate.setText("Bitrate: -");
            lblDuracion.setText("Duracion: -");
            
        }catch(SocketTimeoutException ste){
            log("Error: No se recibio respuesta del servidor");
            JOptionPane.showMessageDialog(this,
                "No se pudo conectar al servidor.","Error",JOptionPane.ERROR_MESSAGE);
        }catch(Exception ex){
            log("Error: "+ex.getMessage());
        }//catch
    }//conectar
    
    private void solicitarMetadatos(String cancion){
        try{
            if(cl==null || cl.isClosed()) return;
            String cmdInfo = "INFO:"+cancion;
            byte[] binfo = cmdInfo.getBytes();
            cl.setSoTimeout(3000);
            cl.send(new DatagramPacket(binfo,binfo.length,dst,pto));
            
            byte[] resp = new byte[65535];
            DatagramPacket pr = new DatagramPacket(resp,resp.length);
            cl.receive(pr);
            
            String meta = new String(pr.getData(),0,pr.getLength(),"UTF-8");
            String[] campos = meta.split("\\|");
            for(String campo : campos){
                if(campo.startsWith("ARTISTA:")) lblArtista.setText("Artista: "+campo.substring(8));
                else if(campo.startsWith("ALBUM:")) lblAlbum.setText("Album: "+campo.substring(6));
                else if(campo.startsWith("BITRATE:")) lblBitrate.setText("Bitrate: "+campo.substring(8));
                else if(campo.startsWith("DURACION:")) lblDuracion.setText("Duracion: "+campo.substring(9));
            }//for
        }catch(Exception ex){
            // No bloquear si falla la consulta de metadatos
        }//catch
    }//solicitarMetadatos
    
    private void descargarYReproducir(){
        int sel = listaCanciones.getSelectedIndex();
        if(sel==-1){
            JOptionPane.showMessageDialog(this,
                "Seleccione una cancion de la lista.","Aviso",JOptionPane.WARNING_MESSAGE);
            return;
        }//if
        
        String cancion = modeloLista.get(sel);
        btnDescargar.setEnabled(false);
        btnConectar.setEnabled(false);
        
        // Hilo de transferencia (SwingWorker maneja la UI + descarga)
        SwingWorker<Void,String> hiloTransferencia = new SwingWorker<>(){
            @Override
            protected Void doInBackground() throws Exception{
                try{
                    String cmd = "SOLICITAR:"+cancion;
                    byte[] bcmd = cmd.getBytes();
                    cl.send(new DatagramPacket(bcmd,bcmd.length,dst,pto));
                    publish("[Transferencia] Solicitando: "+cancion);
                    
                    cl.setSoTimeout(3000);
                    
                    int totalPaq=-1;
                    byte[][] fragmentos=null;
                    int[] longitudes=null;
                    boolean[] recibidos=null;
                    int paqRecibidos=0;
                    long tamTotal=0;
                    int reintentos=0, maxReintentos=10;
                    int siguienteEscribir=1;
                    
                    PipedOutputStream pos=null;
                    PipedInputStream pis=null;
                    
                    while(totalPaq==-1 || paqRecibidos<totalPaq){
                        try{
                            byte[] buf = new byte[65535];
                            DatagramPacket pq = new DatagramPacket(buf,buf.length);
                            cl.receive(pq);
                            
                            if(totalPaq==-1 && pq.getLength()<200){
                                String posError = new String(pq.getData(),0,pq.getLength());
                                if(posError.startsWith("ERROR:")){
                                    publish(posError);
                                    return null;
                                }//if
                            }//if
                            
                            DataInputStream dis = new DataInputStream(
                                new ByteArrayInputStream(pq.getData()));
                            int numSeq = dis.readInt();
                            int totalP = dis.readInt();
                            String nombre = dis.readUTF();
                            long tamArchivo = dis.readLong();
                            int longDatos = dis.readInt();
                            
                            // Inicializar en primer paquete
                            if(totalPaq==-1){
                                totalPaq = totalP;
                                tamTotal = tamArchivo;
                                fragmentos = new byte[totalPaq+1][];
                                longitudes = new int[totalPaq+1];
                                recibidos = new boolean[totalPaq+1];
                                
                                publish("[Transferencia] "+nombre+" ("+tamArchivo+" bytes, "+totalPaq+" paquetes)");
                                
                                // === CREAR PIPE ===
                                pos = new PipedOutputStream();
                                pis = new PipedInputStream(pos, (int)tamTotal);
                                publish("[Transferencia] Pipe creado (buffer: "+tamTotal+" bytes)");
                                
                                // === INICIAR HILO REPRODUCTOR ===
                                PipedInputStream pisFinal = pis;
                                reproductor = new Thread(() -> {
                                    try{
                                        log("[Reproductor] Hilo iniciado - leyendo del pipe...");
                                        playerActual = new Player(pisFinal);
                                        log("[Reproductor] Reproduciendo: "+cancion);
                                        SwingUtilities.invokeLater(() -> {
                                            barraProgreso.setString("Reproduciendo: "+cancion);
                                            btnDetener.setEnabled(true);
                                        });
                                        playerActual.play();
                                        log("[Reproductor] Reproduccion finalizada.");
                                    }catch(JavaLayerException jle){
                                        log("[Reproductor] Error: "+jle.getMessage());
                                    }//catch
                                });
                                reproductor.start();
                                publish("[Transferencia] Hilo reproductor iniciado");
                            }//if
                            
                            // Guardar fragmento
                            if(!recibidos[numSeq]){
                                byte[] datos = new byte[longDatos];
                                dis.readFully(datos);
                                fragmentos[numSeq] = datos;
                                longitudes[numSeq] = longDatos;
                                recibidos[numSeq] = true;
                                paqRecibidos++;
                                
                                int progreso = (paqRecibidos*100)/totalPaq;
                                setProgress(progreso);
                                publish("[Transferencia] Paquete "+numSeq+"/"+totalPaq+" ("+progreso+"%)");
                                
                                // Escribir al pipe EN ORDEN
                                while(siguienteEscribir<=totalPaq && recibidos[siguienteEscribir]){
                                    pos.write(fragmentos[siguienteEscribir],0,longitudes[siguienteEscribir]);
                                    fragmentos[siguienteEscribir] = null;
                                    siguienteEscribir++;
                                }//while
                                pos.flush();
                            }//if
                            
                            reintentos=0;
                            
                        }catch(SocketTimeoutException ste){
                            reintentos++;
                            if(reintentos>maxReintentos){
                                publish("[Transferencia] Maximo reintentos alcanzado.");
                                if(pos!=null) pos.close();
                                return null;
                            }//if
                            if(totalPaq==-1){
                                publish("[Transferencia] Timeout! Reenviando solicitud ("+reintentos+"/"+maxReintentos+")");
                                cl.send(new DatagramPacket(bcmd,bcmd.length,dst,pto));
                            }else{
                                for(int i=1;i<=totalPaq;i++){
                                    if(!recibidos[i]){
                                        publish("[Transferencia] Timeout! Solicitando paquete "+i+" ("+reintentos+"/"+maxReintentos+")");
                                        String re = "REENVIAR:"+i;
                                        byte[] br = re.getBytes();
                                        cl.send(new DatagramPacket(br,br.length,dst,pto));
                                        break;
                                    }//if
                                }//for
                            }//else
                        }//catch
                    }//while
                    
                    // Cerrar pipe
                    publish("[Transferencia] Descarga completa! Cerrando pipe...");
                    pos.close();
                    setProgress(100);
                    
                    // Esperar hilo reproductor
                    publish("[Transferencia] Esperando fin de reproduccion...");
                    reproductor.join();
                    publish("Sesion finalizada.");
                    
                }catch(Exception e){
                    publish("Error: "+e.getMessage());
                    e.printStackTrace();
                }//catch
                return null;
            }//doInBackground
            
            @Override
            protected void process(java.util.List<String> chunks){
                for(String msg : chunks) log(msg);
            }//process
            
            @Override
            protected void done(){
                btnDescargar.setEnabled(true);
                btnConectar.setEnabled(true);
                btnDetener.setEnabled(false);
                barraProgreso.setString("Seleccione una cancion");
            }//done
        };
        
        hiloTransferencia.addPropertyChangeListener(evt -> {
            if("progress".equals(evt.getPropertyName())){
                int val = (Integer)evt.getNewValue();
                barraProgreso.setValue(val);
                if(val<100) barraProgreso.setString("Descargando: "+val+"%");
            }//if
        });
        
        hiloTransferencia.execute();
    }//descargarYReproducir
    
    private void detener(){
        if(playerActual!=null){
            playerActual.close();
            playerActual = null;
            log("[Reproductor] Detenido por el usuario.");
            barraProgreso.setString("Detenido");
            btnDetener.setEnabled(false);
        }//if
    }//detener
    
    public static void main(String[] args){
        try{
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        }catch(Exception e){}//catch
        SwingUtilities.invokeLater(() -> new ClienteGUI().setVisible(true));
    }//main
}//class
