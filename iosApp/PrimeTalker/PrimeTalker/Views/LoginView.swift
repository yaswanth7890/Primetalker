import SwiftUI

struct LoginView: View {

    @State private var phoneNumber = ""
    @State private var otp = ""

    @State private var otpSent = false

    @State private var timerText = "00:30"

    var body: some View {

        GeometryReader { geometry in

            ZStack {

                Color(
                    red: 229/255,
                    green: 238/255,
                    blue: 228/255
                )
                .ignoresSafeArea()

                ScrollView {

                    VStack {

                        Spacer()

                        VStack(spacing: 18) {

                            // Logo
                            Image("app_logo")
                                .resizable()
                                .scaledToFit()
                                .frame(width: 220)

                            if !otpSent {

                                // Subtitle
                                Text("Speak Beyond Languages")
                                    .font(.system(size: 18))
                                    .foregroundColor(.gray)

                                // Phone Number
                                TextField("Phone Number", text: $phoneNumber)
                                    .keyboardType(.phonePad)
                                    .font(.system(size: 18))
                                    .padding(.horizontal, 15)
                                    .frame(height: 56)
                                    .background(Color.white)
                                    .overlay(
                                        RoundedRectangle(cornerRadius: 6)
                                            .stroke(Color.gray.opacity(0.5), lineWidth: 1)
                                    )

                                // Send OTP
                                Button {

                                    otpSent = true

                                } label: {

                                    Text("Send OTP")
                                        .font(.system(size: 20, weight: .bold))
                                        .foregroundColor(.white)
                                        .frame(maxWidth: .infinity)
                                        .frame(height: 56)
                                        .background(Color.green)
                                        .cornerRadius(14)

                                }

                            } else {

                                Text("OTP sent to")
                                    .font(.system(size: 17))
                                    .foregroundColor(.gray)

                                Text(phoneNumber.isEmpty ? "+91 xxxxxxxxxx" : phoneNumber)
                                    .font(.system(size: 22, weight: .semibold))
                                    .foregroundColor(.primary)

                                Button {

                                    otpSent = false
                                    otp = ""

                                } label: {

                                    Text("← Change Phone Number")
                                        .font(.system(size: 17, weight: .medium))
                                        .foregroundColor(.blue)

                                }

                                VStack(alignment: .leading, spacing: 8) {

                                    Text("Enter OTP")
                                        .font(.system(size: 15))
                                        .foregroundColor(.gray)

                                    TextField("Enter OTP", text: $otp)
                                        .keyboardType(.numberPad)
                                        .font(.system(size: 18))
                                        .padding(.horizontal, 15)
                                        .frame(height: 56)
                                        .background(Color.white)
                                        .overlay(
                                            RoundedRectangle(cornerRadius: 6)
                                                .stroke(Color.green, lineWidth: 1)
                                        )

                                }

                                Text("Resend OTP in \(timerText)")
                                    .font(.system(size: 16))
                                    .foregroundColor(.orange)

                                Button {

                                } label: {

                                    Text("Verify OTP")
                                        .font(.system(size: 20, weight: .bold))
                                        .foregroundColor(.white)
                                        .frame(maxWidth: .infinity)
                                        .frame(height: 56)
                                        .background(
                                            otp.count == 6
                                            ? Color.green
                                            : Color.green.opacity(0.35)
                                        )
                                        .cornerRadius(14)

                                }
                                .disabled(otp.count != 6)

                            }

                        }
                        .padding(.horizontal, 24)
                        .padding(.vertical, 30)
                        .frame(maxWidth: 420)
                        .background(Color.white)
                        .cornerRadius(24)
                        .shadow(
                            color: .black.opacity(0.12),
                            radius: 18,
                            x: 0,
                            y: 8
                        )
                        .padding(.horizontal, 24)

                        Spacer()

                    }
                    .frame(minHeight: geometry.size.height)

                }

            }

        }

    }

}

#Preview {
    LoginView()
}
