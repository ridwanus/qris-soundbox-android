package com.qrissoundbox.app
object QRISUtils {
 fun crc16CcittFalse(input:String):String{var crc=0xFFFF;for(b in input.toByteArray(Charsets.US_ASCII)){crc=crc xor ((b.toInt() and 255) shl 8);repeat(8){crc=if(crc and 0x8000!=0)(crc shl 1) xor 0x1021 else crc shl 1;crc=crc and 0xFFFF}};return "%04X".format(crc)}
 // Eksperimen TLV. Tidak menjamin QR dinamis diterbitkan/diterima acquirer.
 fun staticToDynamic(raw:String,amount:Long):String{require(amount>0);val s=raw.trim();require(s.length>=8&&s.takeLast(8).startsWith("6304"));val body=s.dropLast(8);val items=mutableListOf<Pair<String,String>>();var p=0;while(p<body.length){require(p+4<=body.length);val tag=body.substring(p,p+2);val len=body.substring(p+2,p+4).toInt();p+=4;require(p+len<=body.length);items+=tag to body.substring(p,p+len);p+=len};val i=items.indexOfFirst{it.first=="01"};require(i>=0&&items[i].second=="11");items[i]="01" to "12";val a=items.indexOfFirst{it.first=="54"};val v="54" to amount.toString();if(a>=0)items[a]=v else items.add(v);val rebuilt=items.joinToString(""){(t,x)->require(x.length<=99);t+"%02d".format(x.length)+x};val input=rebuilt+"6304";return input+crc16CcittFalse(input)}
}
