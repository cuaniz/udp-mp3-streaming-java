package com.mycompany.practica3udp;

import java.net.*;
import java.io.*;
import java.util.Scanner;
import javazoom.jl.player.Player;
import javazoom.jl.decoder.JavaLayerException;

/**
 *
 * @author axele
 */
public class Cliente {
    public static void main(String[] args){
      try{  
          int pto=9999;
          String dir="127.0.0.1";
          InetAddress dst = InetAddress.getByName(dir);
          DatagramSocket cl = new DatagramSocket();
          Scanner sc = new Scanner(System.in);
          int maxReintentos = 10;
          
          // ===== 1. SOLICITAR CATALOGO =====
          System.out.println("Conectando al servidor "+dir+":"+pto+"...");
          byte[] bcat = "CATALOGO".getBytes();
          cl.send(new DatagramPacket(bcat,bcat.length,dst,pto));
          
          byte[] resp = new byte[65535];
          DatagramPacket pr = new DatagramPacket(resp,resp.length);
          cl.receive(pr);
          
          String catalogo = new String(pr.getData(),0,pr.getLength());
          if(catalogo.startsWith("ERROR:")){
              System.out.println(catalogo);
              return;
          }//if
          
          String[] canciones = catalogo.split("\\|");
          
          System.out.println("\n============================================");
          System.out.println("   CATALOGO DE CANCIONES (Practica 3)");
          System.out.println("============================================");
          for(int i=0;i<canciones.length;i++){
              System.out.println("  "+(i+1)+". "+canciones[i]);
          }//for
          System.out.println("============================================");
          
          // ===== 2. SELECCIONAR CANCION =====
          System.out.print("\nSeleccione el numero de cancion: ");
          int sel = sc.nextInt();
          if(sel<1 || sel>canciones.length){
              System.out.println("Seleccion invalida.");
              return;
          }//if
          String cancionElegida = canciones[sel-1];
          
          // ===== 3. SOLICITAR METADATOS =====
          System.out.println("\nObteniendo metadatos de: "+cancionElegida);
          String cmdInfo = "INFO:"+cancionElegida;
          byte[] binfo = cmdInfo.getBytes();
          cl.send(new DatagramPacket(binfo,binfo.length,dst,pto));
          
          byte[] respInfo = new byte[65535];
          DatagramPacket prInfo = new DatagramPacket(respInfo,respInfo.length);
          cl.receive(prInfo);
          
          String metadatos = new String(prInfo.getData(),0,prInfo.getLength(),"UTF-8");
          String[] campos = metadatos.split("\\|");
          System.out.println("--------------------------------------------");
          for(String campo : campos){
              System.out.println("  "+campo);
          }//for
          System.out.println("--------------------------------------------");
          
          // ===== 4. SOLICITAR CANCION =====
          String cmd = "SOLICITAR:"+cancionElegida;
          byte[] bcmd = cmd.getBytes();
          cl.send(new DatagramPacket(bcmd,bcmd.length,dst,pto));
          System.out.println("\nSolicitando descarga de: "+cancionElegida);
          
          // ===== 5. CONFIGURAR TIMEOUT =====
          cl.setSoTimeout(3000);
          
          // ===== 6. RECIBIR PAQUETES CON HILOS Y PIPE =====
          int totalPaq = -1;
          byte[][] fragmentos = null;   // buffer para paquetes fuera de orden
          int[] longitudes = null;
          boolean[] recibidos = null;
          int paqRecibidos = 0;
          long tamTotal = 0;
          int reintentos = 0;
          int siguienteEscribir = 1;    // proximo paquete a escribir al pipe
          
          PipedOutputStream pos = null;
          PipedInputStream pis = null;
          Thread reproductor = null;
          
          System.out.println("Esperando paquetes (timeout: 3 seg)...\n");
          
          while(totalPaq==-1 || paqRecibidos<totalPaq){
              try{
                  byte[] buf = new byte[65535];
                  DatagramPacket pq = new DatagramPacket(buf,buf.length);
                  cl.receive(pq);
                  
                  // Revisar error del servidor
                  if(totalPaq==-1 && pq.getLength()<200){
                      String posibleError = new String(pq.getData(),0,pq.getLength());
                      if(posibleError.startsWith("ERROR:")){
                          System.out.println(posibleError);
                          return;
                      }//if
                  }//if
                  
                  // Leer encabezado
                  DataInputStream dis = new DataInputStream(new ByteArrayInputStream(pq.getData()));
                  int numSeq = dis.readInt();
                  int totalP = dis.readInt();
                  String nombre = dis.readUTF();
                  long tamArchivo = dis.readLong();
                  int longDatos = dis.readInt();
                  
                  // Inicializar en el primer paquete
                  if(totalPaq==-1){
                      totalPaq = totalP;
                      tamTotal = tamArchivo;
                      fragmentos = new byte[totalPaq+1][];
                      longitudes = new int[totalPaq+1];
                      recibidos = new boolean[totalPaq+1];
                      
                      System.out.println("Archivo: "+nombre+" ("+tamArchivo+" bytes, "+totalPaq+" paquetes)");
                      
                      // Crear pipe con buffer del tamaño del archivo
                      pos = new PipedOutputStream();
                      pis = new PipedInputStream(pos, (int)tamTotal);
                      System.out.println("Pipe creado con buffer de "+tamTotal+" bytes");
                      
                      // Iniciar hilo reproductor
                      PipedInputStream pisFinal = pis;
                      String cancionFinal = cancionElegida;
                      reproductor = new Thread(() -> {
                          try{
                              System.out.println("[Hilo Reproductor] Iniciado - esperando datos del pipe...");
                              Player player = new Player(pisFinal);
                              System.out.println("[Hilo Reproductor] Reproduciendo: "+cancionFinal);
                              player.play();
                              System.out.println("[Hilo Reproductor] Reproduccion finalizada.");
                          }catch(JavaLayerException jle){
                              System.err.println("[Hilo Reproductor] Error: "+jle.getMessage());
                          }//catch
                      });
                      reproductor.start();
                      System.out.println("[Hilo Transferencia] Recibiendo paquetes UDP...\n");
                  }//if
                  
                  // Guardar fragmento si no es duplicado
                  if(!recibidos[numSeq]){
                      byte[] datos = new byte[longDatos];
                      dis.readFully(datos);
                      fragmentos[numSeq] = datos;
                      longitudes[numSeq] = longDatos;
                      recibidos[numSeq] = true;
                      paqRecibidos++;
                      System.out.println("[Hilo Transferencia] Recibido paquete "+numSeq+"/"+totalPaq+" ("+paqRecibidos+"/"+totalPaq+")");
                      
                      // Escribir al pipe EN ORDEN
                      while(siguienteEscribir<=totalPaq && recibidos[siguienteEscribir]){
                          pos.write(fragmentos[siguienteEscribir], 0, longitudes[siguienteEscribir]);
                          System.out.println("[Hilo Transferencia] Escrito paquete "+siguienteEscribir+" al pipe");
                          fragmentos[siguienteEscribir] = null; // liberar memoria
                          siguienteEscribir++;
                      }//while
                      pos.flush();
                      
                  }else{
                      System.out.println("[Hilo Transferencia] Paquete "+numSeq+" duplicado, ignorando.");
                  }//else
                  
                  reintentos = 0;
                  
              }catch(SocketTimeoutException ste){
                  reintentos++;
                  
                  if(reintentos > maxReintentos){
                      System.out.println("\nSe alcanzo el maximo de reintentos ("+maxReintentos+"). Abortando.");
                      if(pos!=null) pos.close();
                      cl.close();
                      return;
                  }//if
                  
                  if(totalPaq==-1){
                      System.out.println("[Hilo Transferencia] Timeout! Reenviando solicitud... ("+reintentos+"/"+maxReintentos+")");
                      cl.send(new DatagramPacket(bcmd,bcmd.length,dst,pto));
                  }else{
                      // Buscar primer paquete faltante
                      for(int i=1;i<=totalPaq;i++){
                          if(!recibidos[i]){
                              System.out.println("[Hilo Transferencia] Timeout! Solicitando paquete "+i+" ("+reintentos+"/"+maxReintentos+")");
                              String reenviar = "REENVIAR:"+i;
                              byte[] br = reenviar.getBytes();
                              cl.send(new DatagramPacket(br,br.length,dst,pto));
                              break;
                          }//if
                      }//for
                  }//else
                  
              }//catch timeout
          }//while
          
          // ===== 7. CERRAR PIPE Y ESPERAR REPRODUCTOR =====
          System.out.println("\n============================================");
          System.out.println("[Hilo Transferencia] Descarga completa!");
          System.out.println("[Hilo Transferencia] Cerrando pipe...");
          pos.close(); // el reproductor sabra que no hay mas datos
          
          System.out.println("[Hilo Transferencia] Esperando a que termine la reproduccion...");
          reproductor.join(); // esperar a que el hilo reproductor termine
          
          System.out.println("============================================");
          System.out.println("Sesion finalizada.");
          
          cl.close();
          sc.close();
          
      }catch(Exception e){
          e.printStackTrace();
      }//catch
    }//main
}//class
