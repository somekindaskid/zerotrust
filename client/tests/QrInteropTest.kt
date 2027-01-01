package life.zerotrust.dev

import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader

/** Reads only ephemeral synthetic matrix data from the Node test driver via stdin. */
fun main() {
    val size = readln().toInt()
    check(size in 21..177)
    val bits = readln()
    check(bits.length == size*size)
    val width = (size+8)*6
    val pixels = IntArray(width*width) { index ->
        val x=index%width/6-4; val y=index/width/6-4
        if(x in 0 until size && y in 0 until size && bits[y*size+x]=='1') -0x1000000 else -1
    }
    val source = RGBLuminanceSource(width,width,pixels)
    val decoded = QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source))).text
    val expected = readln()
    val details = PairingCode.parse(decoded)
    check(details.device == expected && details.endpoint == "https://backup.example.com")
    println("PASS: Node QR matrix decoded by Android ZXing core and strict Kotlin pairing parser")
}
