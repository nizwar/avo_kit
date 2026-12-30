import AvoGameLink
import Testing

/// What each kind of controller reports, byte by byte.
@Suite struct ControllerReportTests {
    /// The bits a descriptor's Input items add up to (and its report ID).
    private func inputBits(_ descriptor: [UInt8]) -> Int {
        var index = 0, size = 0, count = 0, bits = 0, hasID = false
        while index < descriptor.count {
            let prefix = descriptor[index]
            let length = [0, 1, 2, 4][Int(prefix & 3)]
            let value = (0..<length).reduce(0) { $0 | Int(descriptor[index + 1 + $1]) << (8 * $1) }
            switch prefix & 0xFC {
            case 0x74: size = value
            case 0x94: count = value
            case 0x84: hasID = true
            case 0x80: bits += size * count
            default: break
            }
            index += 1 + length
        }
        #expect(index == descriptor.count, "the last item is cut off")
        return bits + (hasID ? 8 : 0)
    }

    @Test(arguments: ControllerKind.allCases)
    func aReportIsAsLongAsItsDescriptorSays(_ kind: ControllerKind) {
        #expect(inputBits(kind.reportDescriptor) == kind.reportLength * 8)
        #expect(kind.report(.neutral).count == kind.reportLength)
        let all = ControllerState(buttons: ControllerButtons(rawValue: 0x3FFFF), leftX: .min, leftY: .min, rightX: .max, rightY: .max,
                                  leftTrigger: 255, rightTrigger: 255)
        #expect(kind.report(all, sequence: 255).count == kind.reportLength)
    }

    @Test(arguments: ControllerKind.allCases)
    func collectionsClose(_ kind: ControllerKind) {
        var open = 0, index = 0
        let descriptor = kind.reportDescriptor
        while index < descriptor.count {
            if descriptor[index] & 0xFC == 0xA0 { open += 1 }
            if descriptor[index] & 0xFC == 0xC0 { open -= 1 }
            index += 1 + [0, 1, 2, 4][Int(descriptor[index] & 3)]
        }
        #expect(open == 0)
    }

    @Test func xbox() {
        let rest = ControllerKind.xbox.report(.neutral)
        #expect(rest == [0x01, 0x00, 0x80, 0x00, 0x80, 0x00, 0x80, 0x00, 0x80, 0, 0, 0, 0, 0, 0, 0, 0])
        let held = ControllerKind.xbox.report(ControllerState(buttons: [.a, .y, .menu, .up, .right], leftX: 32767, leftY: 32767,
                                                              rightTrigger: 255))
        #expect(Array(held[1...4]) == [0xFF, 0xFF, 0x01, 0x00], "up is a stick's low end")
        #expect(Array(held[11...12]) == [0xFF, 0x03])
        #expect(held[13] == 2, "up and right")
        #expect(Array(held[14...15]) == [0b0001_0001, 0b0000_1000])
    }

    @Test func playStation() {
        let state = ControllerState(buttons: [.a, .leftTrigger, .options, .home], leftY: 32767)
        let four = ControllerKind.dualShock4.report(state, sequence: 3)
        #expect(Array(four[0...9]) == [0x01, 0x80, 0x00, 0x80, 0x80, 0x28, 0b0001_0100, 0b0000_1101, 255, 0])
        let five = ControllerKind.dualSense.report(state, sequence: 3)
        #expect(Array(five[0...10]) == [0x01, 0x80, 0x00, 0x80, 0x80, 255, 0, 3, 0x28, 0b0001_0100, 0x01])
    }

    @Test func motionAndTouchpad() {
        let motion = ControllerMotion(gyro: [160, -320, 48], accel: [0, 8192, -4096], micros: 1600)
        let touches = [ControllerTouch(down: true, x: 65535, y: 65535, id: 5), ControllerTouch(id: 4)]
        let sensors: [UInt8] = [160, 0, 0xC0, 0xFE, 48, 0, 0, 0, 0x00, 0x20, 0x00, 0xF0]
        let state = ControllerState(buttons: .touchpad)
        let four = ControllerKind.dualShock4.report(state, motion: motion, touches: touches)
        #expect(four[7] == 2)
        #expect(Array(four[10...11]) == [0x2C, 0x01], "300 ticks of 16/3 µs")
        #expect(Array(four[13...24]) == sensors)
        // 1919 = 0x77F and 941 = 0x3AD.
        #expect(Array(four[35...42]) == [5, 0x7F, 0xD7, 0x3A, 0x84, 0, 0, 0])
        let five = ControllerKind.dualSense.report(state, motion: motion, touches: touches)
        #expect(five[10] == 2)
        #expect(Array(five[16...27]) == sensors)
        #expect(Array(five[28...31]) == [0xC0, 0x12, 0, 0], "4800 ticks of 1/3 µs")
        // 1079 = 0x437.
        #expect(Array(five[33...36]) == [5, 0x7F, 0x77, 0x43])
        // The others have neither.
        #expect(ControllerKind.xbox.report(state, motion: motion, touches: touches) == ControllerKind.xbox.report(.neutral))
    }

    /// The scale a host works out from the calibration is the one `ControllerMotion` is in.
    @Test(arguments: [(ControllerKind.dualShock4, UInt8(0x02)), (.dualSense, 0x05)])
    func calibrationIsNominal(_ kind: ControllerKind, _ id: UInt8) throws {
        let report = try #require(kind.featureReport(id))
        func value(_ index: Int) -> Int { Int(Int16(bitPattern: UInt16(report[index]) | UInt16(report[index + 1]) << 8)) }
        for axis in 0..<3 {
            #expect(value(1 + 2 * axis) == 0)
            #expect((value(7 + 4 * axis) - value(9 + 4 * axis)) / (value(19) + value(21)) == 16)
            #expect((value(23 + 4 * axis) - value(25 + 4 * axis)) / 2 == 8192)
        }
        #expect(report[0] == id)
        #expect(ControllerKind.xbox.featureReport(id) == nil)
    }

    @Test func generic() {
        let held = ControllerKind.generic.report(ControllerState(buttons: [.b, .rightTrigger, .left], leftY: 32767, leftTrigger: 10))
        #expect(held == [0b1000_0010, 0, 7, 0, 0, 0x01, 0x80, 0, 0, 0, 0, 10, 255])
    }

    @Test func oppositeDirectionsCancelOut() {
        #expect(ControllerKind.generic.report(ControllerState(buttons: [.left, .right]))[2] == 0)
        #expect(ControllerKind.generic.report(ControllerState(buttons: [.left, .right, .down]))[2] == 5)
    }

    @Test func aTestProcessMayNotMakeControllers() {
        // Signed without Apple's entitlement: no device, and nothing pretends otherwise.
        #expect(!VirtualController.isAvailable)
        #expect(VirtualController(kind: .generic) == nil)
    }
}
