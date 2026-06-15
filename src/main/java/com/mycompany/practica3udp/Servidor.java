package com.mycompany.practica3udp;

import java.net.*;
import java.io.*;
import org.jaudiotagger.audio.AudioFile;
import org.jaudiotagger.audio.AudioFileIO;
import org.jaudiotagger.audio.mp3.MP3AudioHeader;
import org.jaudiotagger.tag.Tag;
import org.jaudiotagger.tag.FieldKey;

/**
 *
 * @author axele
 */
public class Servidor {
    
    // Variables para retransmision del archivo actual
    static byte[] archivoActual = null;
    static String nombreActual = "";
    static long tamActual = 0;
    static int totalPaquetes = 0;
    static int tam = 40000; // tamaño de cada fragmento
    
    public static void main(String[] args){
      try{  
          int pto=9999;
          DatagramSocket s = new DatagramSocket(pto);
          s.setReuseAddress(true);
          
          // Verificar carpeta de canciones
          File carpeta = new File("canciones");
          if(!carpeta.exists()){
              carpeta.mkdir();
              System.out.println("Se creo la carpeta 'canciones/'. Coloque archivos MP3 ahi.");
              System.out.println("Reinicie el servidor despues de agregar canciones.");
              return;
          }//if
          
          String[] canciones = carpeta.list((dir, name) -> name.toLowerCase().endsWith(".mp3"));
          if(canciones==null || canciones.length==0){
              System.out.println("No se encontraron archivos MP3 en la carpeta 'canciones/'");
              System.out.println("Coloque archivos .mp3 y reinicie el servidor.");
              return;
          }//if
          
          System.out.println("Servidor UDP (Practica 3) iniciado en puerto "+pto);
          System.out.println("Canciones disponibles:");
          for(int i=0;i<canciones.length;i++){
              System.out.println("  "+(i+1)+". "+canciones[i]);
          }//for
          System.out.println("Esperando comandos de clientes...\n");
          
          for(;;){
              byte[] b = new byte[65535];
              DatagramPacket p = new DatagramPacket(b,b.length);
              s.receive(p);
              
              String comando = new String(p.getData(),0,p.getLength());
              InetAddress dirCl = p.getAddress();
              int ptoCl = p.getPort();
              
              System.out.println("Comando recibido: \""+comando+"\" desde "+dirCl+":"+ptoCl);
              
              // --- Comando CATALOGO ---
              if(comando.equals("CATALOGO")){
                  canciones = carpeta.list((dir, name) -> name.toLowerCase().endsWith(".mp3"));
                  StringBuilder sb = new StringBuilder();
                  for(int i=0;i<canciones.length;i++){
                      if(i>0) sb.append("|");
                      sb.append(canciones[i]);
                  }//for
                  byte[] resp = sb.toString().getBytes();
                  DatagramPacket pr = new DatagramPacket(resp,resp.length,dirCl,ptoCl);
                  s.send(pr);
                  System.out.println("Catalogo enviado ("+canciones.length+" canciones)\n");
              
              // --- Comando INFO ---
              }else if(comando.startsWith("INFO:")){
                  String nombreInfo = comando.substring(5);
                  File archivoInfo = new File("canciones"+File.separator+nombreInfo);
                  String respInfo = obtenerMetadatos(archivoInfo, nombreInfo);
                  byte[] binfo = respInfo.getBytes("UTF-8");
                  s.send(new DatagramPacket(binfo,binfo.length,dirCl,ptoCl));
                  System.out.println("Metadatos enviados para: "+nombreInfo+"\n");
              
              // --- Comando SOLICITAR ---
              }else if(comando.startsWith("SOLICITAR:")){
                  nombreActual = comando.substring(10);
                  File archivo = new File("canciones"+File.separator+nombreActual);
                  
                  if(!archivo.exists()){
                      byte[] err = "ERROR:Archivo no encontrado".getBytes();
                      s.send(new DatagramPacket(err,err.length,dirCl,ptoCl));
                      System.out.println("ERROR: archivo '"+nombreActual+"' no encontrado\n");
                      continue;
                  }//if
                  
                  // Leer archivo completo
                  tamActual = archivo.length();
                  archivoActual = new byte[(int)tamActual];
                  DataInputStream dis = new DataInputStream(new FileInputStream(archivo));
                  dis.readFully(archivoActual);
                  dis.close();
                  
                  // Calcular total de paquetes
                  totalPaquetes = (int)(tamActual / tam);
                  if(tamActual % tam > 0) totalPaquetes++;
                  
                  System.out.println("Enviando: "+nombreActual+" ("+tamActual+" bytes, "+totalPaquetes+" paquetes)");
                  
                  // Enviar todos los paquetes
                  for(int i=1;i<=totalPaquetes;i++){
                      DatagramPacket pq = crearPaquete(i,dirCl,ptoCl);
                      s.send(pq);
                      System.out.println("  Enviado paquete "+i+" de "+totalPaquetes);
                      Thread.sleep(50);
                  }//for
                  System.out.println("Envio completo de: "+nombreActual+"\n");
              
              // --- Comando REENVIAR ---
              }else if(comando.startsWith("REENVIAR:")){
                  int numSeq = Integer.parseInt(comando.substring(9));
                  if(archivoActual!=null && numSeq>=1 && numSeq<=totalPaquetes){
                      DatagramPacket pq = crearPaquete(numSeq,dirCl,ptoCl);
                      s.send(pq);
                      System.out.println("  Reenviado paquete "+numSeq+" de "+totalPaquetes+"\n");
                  }else{
                      System.out.println("  ERROR: no se puede reenviar paquete "+numSeq+"\n");
                  }//else
              }//if comandos
              
          }//for
          
      }catch(Exception e){
          e.printStackTrace();
      }//catch
    }//main
    
    /**
     * Extrae metadatos del archivo MP3 usando jaudiotagger
     */
    static String obtenerMetadatos(File archivo, String nombre){
        try{
            AudioFile audioFile = AudioFileIO.read(archivo);
            MP3AudioHeader header = (MP3AudioHeader) audioFile.getAudioHeader();
            Tag tag = audioFile.getTag();
            
            String artista = (tag!=null && tag.getFirst(FieldKey.ARTIST)!=null) 
                ? tag.getFirst(FieldKey.ARTIST) : "Desconocido";
            String album = (tag!=null && tag.getFirst(FieldKey.ALBUM)!=null) 
                ? tag.getFirst(FieldKey.ALBUM) : "Desconocido";
            String bitrate = header.getBitRate();
            String duracion = header.getTrackLengthAsString();
            
            if(artista.isEmpty()) artista = "Desconocido";
            if(album.isEmpty()) album = "Desconocido";
            
            return "ARTISTA:"+artista+"|ALBUM:"+album+"|BITRATE:"+bitrate+" kbps|DURACION:"+duracion+"|ARCHIVO:"+nombre+"|TAMANO:"+archivo.length()+" bytes";
        }catch(Exception e){
            return "ARTISTA:Desconocido|ALBUM:Desconocido|BITRATE:N/A|DURACION:N/A|ARCHIVO:"+nombre+"|TAMANO:"+archivo.length()+" bytes";
        }//catch
    }//obtenerMetadatos
    
    /**
     * Crea un DatagramPacket con la estructura:
     * [numSecuencia(int) | totalPaquetes(int) | nombre(UTF) | tamTotal(long) | longDatos(int) | datos(bytes)]
     */
    static DatagramPacket crearPaquete(int numSeq, InetAddress dst, int ptoDst) throws IOException{
        int inicio = (numSeq-1) * tam;
        int fin = Math.min(inicio + tam, archivoActual.length);
        int longDatos = fin - inicio;
        
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream dos = new DataOutputStream(baos);
        dos.writeInt(numSeq);
        dos.writeInt(totalPaquetes);
        dos.writeUTF(nombreActual);
        dos.writeLong(tamActual);
        dos.writeInt(longDatos);
        dos.write(archivoActual, inicio, longDatos);
        dos.flush();
        
        byte[] paquete = baos.toByteArray();
        return new DatagramPacket(paquete,paquete.length,dst,ptoDst);
    }//crearPaquete
    
}//class
