//
//  HomeView.swift
//  PrimeTalker
//
//  Created by Yaswanth reddy on 05/08/26.
//

import SwiftUI

struct HomeView: View {

    @State private var selectedTab: BottomTab = .translate

    @State private var fromLanguage = "English"
    @State private var toLanguage = "Hindi"

    @State private var inputText = ""
    @State private var translatedText = ""

    var body: some View {

        ZStack(alignment: .bottom) {

            // MARK: - Background

            Color(
                red: 229 / 255,
                green: 238 / 255,
                blue: 228 / 255
            )
            .ignoresSafeArea()

            VStack(spacing: 0) {

                // MARK: - Main Scroll Area

                ScrollView(showsIndicators: false) {

                    VStack(spacing: 0) {

                        // MARK: - Header

                        VStack(spacing: 8) {

                            Spacer()
                                .frame(height: 5)

                            Image("app_logo")
                                .resizable()
                                .scaledToFit()
                                .frame(width: 200)

                            Text("Translate Instantly")
                                .font(
                                    .system(
                                        size: 24,
                                        weight: .bold
                                    )
                                )
                                .foregroundColor(
                                    Color(
                                        red: 30 / 255,
                                        green: 41 / 255,
                                        blue: 59 / 255
                                    )
                                )

                            Text("Voice • Text • Calls")
                                .font(
                                    .system(size: 14)
                                )
                                .foregroundColor(.gray)
                        }
                        .padding(.bottom, 24)


                        // MARK: - Language Selection

                        HStack(spacing: 0) {

                            // FROM

                            VStack(
                                alignment: .leading,
                                spacing: 5
                            ) {

                                Text("From")
                                    .font(.caption)
                                    .foregroundColor(.gray)

                                Menu {

                                    Button("English") {
                                        fromLanguage = "English"
                                    }

                                    Button("Hindi") {
                                        fromLanguage = "Hindi"
                                    }

                                    Button("Telugu") {
                                        fromLanguage = "Telugu"
                                    }

                                } label: {

                                    HStack(spacing: 6) {

                                        Text(fromLanguage)
                                            .font(
                                                .system(
                                                    size: 18,
                                                    weight: .medium
                                                )
                                            )

                                        Image(
                                            systemName:
                                                "chevron.down"
                                        )
                                        .font(
                                            .system(size: 13)
                                        )
                                    }
                                    .foregroundColor(.blue)
                                }
                            }


                            Spacer()


                            // MARK: - Swap Button

                            Button {

                                let temp = fromLanguage
                                fromLanguage = toLanguage
                                toLanguage = temp

                            } label: {

                                ZStack {

                                    Circle()
                                        .fill(
                                            Color(
                                                red: 229 / 255,
                                                green: 238 / 255,
                                                blue: 228 / 255
                                            )
                                        )
                                        .frame(
                                            width: 58,
                                            height: 58
                                        )

                                    VStack(spacing: -5) {

                                        Image(
                                            systemName:
                                                "arrow.right"
                                        )
                                        .font(
                                            .system(
                                                size: 21,
                                                weight: .bold
                                            )
                                        )
                                        .foregroundColor(
                                            Color(
                                                red: 210 / 255,
                                                green: 35 / 255,
                                                blue: 225 / 255
                                            )
                                        )

                                        Image(
                                            systemName:
                                                "arrow.left"
                                        )
                                        .font(
                                            .system(
                                                size: 21,
                                                weight: .bold
                                            )
                                        )
                                        .foregroundColor(
                                            Color(
                                                red: 30 / 255,
                                                green: 155 / 255,
                                                blue: 235 / 255
                                            )
                                        )
                                    }
                                }
                            }


                            Spacer()


                            // TO

                            VStack(
                                alignment: .trailing,
                                spacing: 5
                            ) {

                                Text("To")
                                    .font(.caption)
                                    .foregroundColor(.gray)

                                Menu {

                                    Button("English") {
                                        toLanguage = "English"
                                    }

                                    Button("Hindi") {
                                        toLanguage = "Hindi"
                                    }

                                    Button("Telugu") {
                                        toLanguage = "Telugu"
                                    }

                                } label: {

                                    HStack(spacing: 6) {

                                        Text(toLanguage)
                                            .font(
                                                .system(
                                                    size: 18,
                                                    weight: .medium
                                                )
                                            )

                                        Image(
                                            systemName:
                                                "chevron.down"
                                        )
                                        .font(
                                            .system(size: 13)
                                        )
                                    }
                                    .foregroundColor(.blue)
                                }
                            }
                        }

                        .padding(.horizontal, 24)
                        .padding(.vertical, 10)
                        .frame(height: 80)
                        .background(Color.white)
                        .cornerRadius(18)
                        .shadow(
                            color: .black.opacity(0.08),
                            radius: 8,
                            x: 0,
                            y: 4
                        )
                        .padding(.horizontal, 12)


                        // MARK: - Space Before Input

                        Spacer()
                            .frame(height: 28)


                        // MARK: - Input Box

                        ZStack(alignment: .topLeading) {

                            TextEditor(text: $inputText)
                                .scrollContentBackground(.hidden)
                                .background(Color.clear)
                                .padding(
                                    EdgeInsets(
                                        top: 8,
                                        leading: 12,
                                        bottom: 50,
                                        trailing: 12
                                    )
                                )


                            // Placeholder

                            if inputText.isEmpty {

                                Text("Type or paste text...")
                                    .font(
                                        .system(size: 20)
                                    )
                                    .foregroundColor(
                                        Color.gray.opacity(0.75)
                                    )
                                    .padding(
                                        .top,
                                        16
                                    )
                                    .padding(
                                        .leading,
                                        20
                                    )
                                    .allowsHitTesting(false)
                            }


                            // MARK: - Bottom Controls

                            VStack {

                                Spacer()

                                HStack(
                                    alignment: .center,
                                    spacing: 6
                                ) {

                                    // MIC

                                    Button {

                                        // Voice input later

                                    } label: {

                                        Image(
                                            systemName:
                                                "mic.fill"
                                        )
                                        .font(
                                            .system(
                                                size: 18,
                                                weight: .medium
                                            )
                                        )
                                        .foregroundColor(.blue)
                                        .frame(
                                            width: 38,
                                            height: 38
                                        )
                                    }


                                    // SEND

                                    Button {

                                        // Translation later

                                    } label: {

                                        Image(
                                            systemName:
                                                "paperplane.fill"
                                        )
                                        .font(
                                            .system(
                                                size: 18,
                                                weight: .medium
                                            )
                                        )
                                        .foregroundColor(.blue)
                                        .frame(
                                            width: 38,
                                            height: 38
                                        )
                                    }
                                }
                                .padding(.trailing, 14)
                                .padding(.bottom, 9)
                                .frame(
                                    maxWidth: .infinity,
                                    alignment: .trailing
                                )
                            }
                        }

                        .frame(height: 160)
                        .background(
                            Color(
                                red: 246 / 255,
                                green: 247 / 255,
                                blue: 250 / 255
                            )
                        )
                        .overlay(
                            RoundedRectangle(
                                cornerRadius: 20
                            )
                            .stroke(
                                Color.gray.opacity(0.65),
                                lineWidth: 1.3
                            )
                        )
                        .cornerRadius(20)
                        .padding(.horizontal, 12)


                        // MARK: - Character Count

                        HStack {

                            Spacer()

                            Text("\(inputText.count)/5000")
                                .font(.caption)
                                .foregroundColor(.gray)

                        }
                        .padding(.horizontal, 28)
                        .padding(.top, 1)


                        // MARK: - Translation Box

                        VStack(
                            alignment: .leading,
                            spacing: 0
                        ) {

                            // Translated text at the TOP

                            Text(
                                translatedText.isEmpty
                                ? "Ready To Translate"
                                : translatedText
                            )
                            .font(
                                .system(size: 20)
                            )
                            .foregroundColor(
                                translatedText.isEmpty
                                ? .gray
                                : .primary
                            )
                            .frame(
                                maxWidth: .infinity,
                                alignment: .leading
                            )


                            Spacer(minLength: 25)


                            // MARK: - Translation Actions

                            HStack(
                                spacing: 6
                            ) {

                                Spacer()

                                // COPY

                                Button {

                                    // Copy later

                                } label: {

                                    Image(
                                        systemName:
                                            "doc.on.doc"
                                    )
                                    .font(
                                        .system(
                                            size: 18,
                                            weight: .medium
                                        )
                                    )
                                    .foregroundColor(.blue)
                                    .frame(
                                        width: 38,
                                        height: 38
                                    )
                                }


                                // AUDIO

                                Button {

                                    // Text to speech later

                                } label: {

                                    Image(
                                        systemName:
                                            "speaker.wave.2.fill"
                                    )
                                    .font(
                                        .system(
                                            size: 18,
                                            weight: .medium
                                        )
                                    )
                                    .foregroundColor(.blue)
                                    .frame(
                                        width: 38,
                                        height: 38
                                    )
                                }
                            }
                        }

                        .padding(24)
                        .frame(
                            minHeight: 170
                        )
                        .background(
                            Color(
                                red: 249 / 255,
                                green: 231 / 255,
                                blue: 255 / 255
                            )
                        )
                        .cornerRadius(20)
                        .shadow(
                            color: .black.opacity(0.08),
                            radius: 7,
                            x: 0,
                            y: 4
                        )
                        .padding(.horizontal, 12)
                        .padding(.top, 28)
                        .padding(.bottom, 115)
                    }
                }


                // MARK: - Bottom Navigation

                BottomNavigationView(
                    selectedTab: $selectedTab
                )
            }
        }
    }
}


#Preview {
    HomeView()
}
